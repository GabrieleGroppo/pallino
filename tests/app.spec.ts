import { expect, test } from '@playwright/test';
import { addTasks, fireworks, lockNote, markdownMode, openSpace, start, TODAY, unlockNote } from './helpers';

test.describe('Welcome', () => {
	test('signing in asks only for the account, not for a name', async ({ page }) => {
		await page.goto(`/tasks?today=${TODAY}`);
		const welcome = page.getByRole('dialog', { name: 'Welcome to Pallino' });
		await welcome.getByRole('button', { name: /I have a Pallino Cloud account/ }).click();
		await expect(welcome.getByLabel('Username or email')).toBeFocused();
		await expect(welcome.getByLabel('Password')).toBeVisible();
		await expect(welcome.getByLabel('First name')).toHaveCount(0);
		await expect(welcome.getByLabel('Last name')).toHaveCount(0);
		await expect(welcome.getByRole('button', { name: 'Start empty' })).toHaveCount(0);
		const signIn = welcome.getByRole('button', { name: 'Sign in to Pallino Cloud' });
		await expect(signIn).toBeDisabled();
		await welcome.getByLabel('Username or email').fill('ada@example.com');
		await welcome.getByLabel('Password').fill('a few words to remember');
		await expect(signIn).toBeEnabled();

		// and back, to start on this browser with a name
		await welcome.getByRole('button', { name: 'Start without an account' }).click();
		await expect(welcome.getByLabel('First name')).toBeVisible();
		await expect(welcome.getByLabel('Password')).toHaveCount(0);
	});
});

test.describe('Tasks', () => {
	test('shows the demo grouped by day, like the design', async ({ page }) => {
		await start(page);
		await expect(page.getByRole('heading', { name: 'All tasks', level: 1 })).toBeVisible();
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
		const list = page.getByRole('listbox', { name: 'Tasks' });
		await expect(list.getByRole('heading', { name: /Inbox/ })).toBeVisible();
		await expect(list.getByRole('heading', { name: /Today\s*Wed 4 Nov/ })).toBeVisible();
		await expect(list.getByRole('heading', { name: /Tomorrow\s*Thu 5 Nov/ })).toBeVisible();
		await expect(page.locator('[data-task]').filter({ hasText: 'Submit Machine Learning assignment' })).toContainText('Deadline Fri 6 Nov, 11:59 PM');
	});

	test('adds a task from what is written on Add, with its chips; with nobody written it is yours', async ({ page }) => {
		await start(page);
		// no field over the list: Add writes the tasks
		await expect(page.getByPlaceholder(/Add a task/)).toHaveCount(0);
		await page.keyboard.press('a');
		const add = page.getByRole('dialog', { name: 'Add' });
		const field = add.getByRole('textbox', { name: 'Task' });
		await field.fill('Call the notary tomorrow at 5pm !!! #docs');
		// what it reads, in its colours as it is typed, and lit on the bar (no Preview, as on the phone since 0.22)
		await expect(add.locator('.mk[data-mark="Day"]')).toHaveText('tomorrow');
		await expect(add.locator('.mk[data-mark="Priority"]')).toHaveText('!!!');
		await expect(add.locator('.mk[data-mark="Tag"]')).toHaveText('#docs');
		const shortcuts = add.getByRole('toolbar', { name: 'Task shortcuts' });
		await expect(shortcuts.getByRole('button', { name: 'Date: Tomorrow · 5pm' })).toHaveClass(/set/);
		await expect(shortcuts.getByRole('button', { name: 'Priority: !!! Urgent' })).toHaveClass(/set/);
		await expect(shortcuts.getByRole('button', { name: 'Person: None' })).not.toHaveClass(/set/);
		await field.press('Enter');
		await add.getByRole('button', { name: 'Close' }).click();
		const row = page.locator('[data-task]').filter({ hasText: 'Call the notary' });
		await expect(row).toContainText('5:00 PM');
		await expect(row).toContainText('#docs');
		await expect(row.locator('.who.me')).toHaveText('GG');
		await expect(page.getByText('17 open · all spaces')).toBeVisible();
		await page.getByRole('button', { name: 'Assigned to me' }).click();
		await expect(page.locator('[data-task]').filter({ hasText: 'Call the notary' })).toBeVisible();
	});

	test('completes a task, and Undo puts it back', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Complete “Call the dentist”' }).click();
		await expect(page.getByText('15 open · all spaces')).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
	});

	test('opens a task beside the list, then in the centre', async ({ page }) => {
		await start(page);
		await page.locator('[data-task]').filter({ hasText: 'Study for Algorithms midterm' }).first().click();
		const detail = page.getByRole('complementary', { name: 'Task details' });
		await expect(detail.getByRole('heading', { name: 'Study for Algorithms midterm' })).toBeVisible();
		await expect(detail).toContainText('Subtasks · 1/3');
		await detail.getByRole('button', { name: 'Open in the center' }).click();
		await expect(page.getByRole('dialog', { name: 'Study for Algorithms midterm' })).toBeVisible();
		await page.keyboard.press('Escape');
		await expect(page.getByRole('dialog', { name: 'Study for Algorithms midterm' })).toBeHidden();
	});

	test('edits a task', async ({ page }) => {
		await start(page);
		await page.locator('[data-task]').filter({ hasText: 'Call the dentist' }).click();
		await page.getByRole('button', { name: 'Edit task' }).click();
		const editor = page.getByRole('dialog', { name: 'Edit task' });
		await editor.getByLabel('Title').fill('Call the dentist again');
		await editor.getByLabel('Priority').selectOption('1');
		await editor.getByRole('button', { name: 'Save' }).click();
		await expect(page.locator('[data-task]').filter({ hasText: 'Call the dentist again' })).toContainText('!!!');
	});

	test('filters: today, and a space from the selector', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Today', exact: true }).click();
		await expect(page.getByRole('listbox', { name: 'Tasks' }).getByRole('heading', { name: /Inbox/ })).toBeHidden();
		await page.getByRole('button', { name: 'Space: All spaces' }).click();
		await page.getByRole('group', { name: 'Spaces', exact: true }).getByRole('link', { name: /Rotaract/ }).click();
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
		// the view stays, in the space chosen
		await expect(page.getByRole('button', { name: 'Today', exact: true })).toHaveAttribute('aria-pressed', 'true');
		await expect(page.getByRole('button', { name: 'Space: Rotaract' })).toBeVisible();
		// its projects only
		await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Charity dinner/ })).toBeVisible();
		await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Thesis/ })).toHaveCount(0);
	});

	test('with all spaces the sidebar has each one and its projects, and keeps them when one is chosen', async ({ page }) => {
		await start(page);
		const main = page.getByRole('navigation', { name: 'Main' });
		const tree = main.getByRole('group', { name: 'Spaces and projects' });
		const rows = [/All spaces\s*16$/, /University\s*7$/, /Inbox\s*1$/, /Thesis\s*2$/, /Exams\s*4$/, /Personal\s*3$/, /Inbox\s*2$/, /Paperwork\s*1$/, /Rotaract\s*6$/, /Inbox\s*1$/, /Charity dinner\s*5$/];
		await expect(tree.getByRole('link')).toHaveText(rows);
		await expect(main.getByRole('link', { name: 'Templates' })).toBeVisible();

		// a project, then a space: the page is theirs, the selector and the tree stay
		await tree.getByRole('link', { name: /^Thesis/ }).click();
		await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Space: All spaces' })).toBeVisible();
		await expect(tree.getByRole('link')).toHaveText(rows);
		await expect(tree.getByRole('link', { name: /^Thesis/ })).toHaveAttribute('aria-current', 'true');
		await tree.getByRole('link', { name: /^Rotaract/ }).click();
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Space: All spaces' })).toBeVisible();
		await expect(tree.getByRole('link')).toHaveText(rows);
		// after a reload too, and in Notes; all spaces are back from the tree
		await page.reload();
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Space: All spaces' })).toBeVisible();
		await main.getByRole('link', { name: /^Notes/ }).click();
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
		await expect(tree.getByRole('link', { name: /^Rotaract/ })).toHaveAttribute('aria-current', 'true');
		await tree.getByRole('link', { name: /All spaces/ }).click();
		await expect(page.getByRole('heading', { name: 'All notes', level: 1 })).toBeVisible();

		// the selector has the last word: a space chosen there has its projects alone, and all of them the tree again
		await tree.getByRole('link', { name: /^University/ }).click();
		await page.getByRole('button', { name: 'Space: All spaces' }).click();
		await page.getByRole('group', { name: 'Spaces', exact: true }).getByRole('link', { name: /University/ }).click();
		await expect(page.getByRole('button', { name: 'Space: University' })).toBeVisible();
		await expect(tree).toHaveCount(0);
		await expect(main.getByRole('heading', { name: 'Projects' })).toBeVisible();
		await main.getByRole('link', { name: /^Exams/ }).click();
		await expect(page.getByRole('heading', { name: 'Exams', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Space: University' })).toBeVisible();
		await page.getByRole('button', { name: 'Space: University' }).click();
		await page.getByRole('group', { name: 'Spaces', exact: true }).getByRole('link', { name: /All spaces/ }).click();
		await expect(tree.getByRole('link')).toHaveCount(11);
	});

	test('a space has all its projects, and an inbox for what is in none', async ({ page }) => {
		await start(page);
		const main = page.getByRole('navigation', { name: 'Main' });
		const tasks = page.locator('[data-task]');
		await page.keyboard.press('s');
		await page.getByRole('group', { name: 'Spaces', exact: true }).getByRole('link', { name: /University/ }).click();
		const projects = main.locator('.group').filter({ has: page.getByRole('heading', { name: 'Projects' }) });
		await expect(projects.getByRole('link')).toHaveText([/All projects\s*7$/, /Inbox\s*1$/, /Thesis\s*2$/, /Exams\s*4$/]);
		await expect(projects.getByRole('link', { name: /All projects/ })).toHaveAttribute('aria-current', 'true');

		// the inbox, as a project; what is written there is in no project
		await projects.getByRole('link', { name: /Inbox/ }).click();
		await expect(page.getByRole('heading', { name: 'Inbox', level: 1 })).toBeVisible();
		await expect(page.getByText('1 open · University')).toBeVisible();
		await expect(tasks).toHaveCount(1);
		await addTasks(page, 'Return the library books');
		await expect(tasks).toHaveCount(2);
		await expect(projects.getByRole('link', { name: /Inbox/ })).toHaveText(/2$/);
		// its notes too, and after a reload
		await main.getByRole('link', { name: /^Notes/ }).click();
		await expect(page.getByRole('heading', { name: 'Inbox', level: 1 })).toBeVisible();
		await page.reload();
		await expect(projects.getByRole('link', { name: /Inbox/ })).toHaveAttribute('aria-current', 'true');
		await main.getByRole('link', { name: /^Tasks/ }).click();
		await expect(tasks).toHaveCount(2);

		// out of a project, all of them
		await projects.getByRole('link', { name: /Thesis/ }).click();
		await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
		await projects.getByRole('link', { name: /All projects/ }).click();
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		await expect(page.getByText('8 open')).toBeVisible();
		await expect(page.getByRole('button', { name: 'Space: University' })).toBeVisible();
	});

	test('Add opens in the space and the project shown, and both can be changed there', async ({ page }) => {
		await start(page);
		const main = page.getByRole('navigation', { name: 'Main' });
		const add = page.getByRole('dialog', { name: 'Add' });
		const says = async (s: string, p: string) => {
			await expect(add.getByRole('button', { name: `Space: ${s}` })).toBeVisible();
			await expect(add.getByRole('button', { name: `Project: ${p}` })).toBeVisible();
		};
		/** Another space, from its menu, each with its colour. */
		const space = async (name: string) => {
			await add.getByRole('button', { name: /^Space:/ }).click();
			await add.getByRole('menu', { name: 'Spaces' }).getByRole('menuitemradio', { name }).click();
		};
		/** Another project, from the choices above the bar. */
		const project = async (name: string) => {
			await add.getByRole('button', { name: /^Project:/ }).click();
			await add.getByRole('group', { name: 'Project' }).getByRole('button', { name, exact: true }).click();
		};
		await main.getByRole('link', { name: /^Exams/ }).click();
		await expect(page.getByRole('heading', { name: 'Exams', level: 1 })).toBeVisible();
		await page.keyboard.press('n');
		await says('University', 'Exams');
		// another project, and another space, whose inbox it goes to
		await project('Thesis');
		await add.getByRole('textbox', { name: 'Task' }).fill('Write the abstract');
		await page.keyboard.press('Enter');
		await expect(add.getByRole('status')).toContainText('Added to University · Thesis');
		await space('Rotaract');
		await says('Rotaract', 'Inbox');
		await add.getByRole('button', { name: 'Close' }).click();

		// a project written in the task is the one it goes in
		await page.keyboard.press('n');
		await says('University', 'Exams');
		await add.getByRole('textbox', { name: 'Task' }).fill('Read chapter 5 &thesis');
		await expect(add.getByRole('button', { name: 'Project: Thesis' })).toBeVisible();

		// what is left there stays as it was chosen, opened again here; over another project, it is that one's
		await project('Inbox');
		await add.getByRole('textbox', { name: 'Task' }).fill('Left here');
		await add.getByRole('button', { name: 'Close' }).click();
		await page.keyboard.press('n');
		await says('University', 'Inbox');
		await add.getByRole('button', { name: 'Close' }).click();
		await main.getByRole('link', { name: /^Charity dinner/ }).click();
		await expect(page.getByRole('heading', { name: 'Charity dinner', level: 1 })).toBeVisible();
		await page.keyboard.press('n');
		await says('Rotaract', 'Charity dinner');
		await expect(add.getByRole('textbox', { name: 'Task' })).toHaveValue('Left here');
		// a note too: its text, its name taken from it
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByRole('textbox', { name: 'Note text' }).fill('# Tables');
		await add.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('article', { name: 'Tables' })).toBeVisible();
		await main.getByRole('link', { name: /^Notes/ }).click();
		await expect(page.getByRole('heading', { name: 'Charity dinner', level: 1 })).toBeVisible();
		await expect(page.locator('[data-note]').filter({ hasText: 'Tables' })).toBeVisible();
	});

	test('on Add, "/" and a space’s name move it there, and a word of two letters changes its kind', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		const space = (name: string) => add.getByRole('button', { name: `Space: ${name}` });
		const field = add.getByRole('textbox', { name: 'Task' });
		await add.getByRole('radio', { name: 'Task' }).click();
		await field.fill('');

		// the spaces come up over the bar; Tab takes the one chosen, and the command goes from the text
		await field.pressSequentially('Book the hall /');
		const offered = add.getByRole('listbox', { name: 'Spaces' });
		await expect(offered.getByRole('option')).toHaveText(['University', 'Personal', 'Rotaract']);
		await field.pressSequentially('r');
		await expect(offered.getByRole('option')).toHaveText(['Rotaract']);
		await expect(offered.getByRole('option', { name: 'Rotaract' })).toHaveAttribute('aria-selected', 'true');
		await field.press('Tab');
		await expect(space('Rotaract')).toBeVisible();
		await expect(field).toHaveValue('Book the hall ');
		await expect(field).toBeFocused();

		// a backslash too, and a space after a name only one space has does it by itself
		await field.pressSequentially('\\uni tomorrow');
		await expect(space('University')).toBeVisible();
		await expect(field).toHaveValue('Book the hall tomorrow');
		// ↓ and Enter choose another; Esc hides the list and leaves Add open
		await field.pressSequentially(' /');
		await field.press('ArrowDown');
		await field.press('Enter');
		await expect(space('Personal')).toBeVisible();
		await field.pressSequentially('/');
		await expect(offered).toBeVisible();
		await field.press('Escape');
		await expect(offered).toBeHidden();
		await expect(add).toBeVisible();
		await field.press('Backspace');

		// "nn ": a note, with what was written as its text, in its editor; Backspace right after gives the letters back
		await field.pressSequentially('nn ');
		await expect(add.getByRole('radio', { name: 'Note' })).toHaveAttribute('aria-checked', 'true');
		const text = add.getByRole('textbox', { name: 'Note text' });
		await expect(text).toHaveText('Book the hall tomorrow');
		await expect(text).toBeFocused();
		await expect(add.getByRole('status')).toHaveText('Now a note');
		await text.press('Backspace');
		await expect(add.getByRole('radio', { name: 'Task' })).toHaveAttribute('aria-checked', 'true');
		await expect(field).toHaveValue('Book the hall tomorrow nn');
		// given back, the word stays a word
		await field.pressSequentially(' ');
		await expect(add.getByRole('radio', { name: 'Task' })).toHaveAttribute('aria-checked', 'true');
		await field.fill('Book the hall tomorrow');

		// and back: "tt " in a note of one line makes it a task again; Backspace right after, a note
		await field.pressSequentially(' nn ');
		await expect(text).toHaveText('Book the hall tomorrow');
		await text.press('End');
		await text.pressSequentially(' tt ');
		await expect(add.getByRole('radio', { name: 'Task' })).toHaveAttribute('aria-checked', 'true');
		await expect(field).toHaveValue('Book the hall tomorrow');
		await expect(field).toBeFocused();
		await expect(add.getByRole('status')).toHaveText('Now a task');
		await field.press('Backspace');
		await expect(add.getByRole('radio', { name: 'Note' })).toHaveAttribute('aria-checked', 'true');
		await expect(text).toHaveText('Book the hall tomorrow tt');
		// given back, the word stays a word; in a note of more lines "tt " is words
		await text.press('End');
		await text.pressSequentially(' ');
		await expect(add.getByRole('radio', { name: 'Note' })).toHaveAttribute('aria-checked', 'true');
		await text.press('Enter');
		await text.pressSequentially('Then tt ');
		await expect(add.getByRole('radio', { name: 'Note' })).toHaveAttribute('aria-checked', 'true');
		await add.getByRole('radio', { name: 'Task' }).click();
		await field.fill('Book the hall tomorrow');

		// "bb " made a bookmark once: now it is two letters like any others
		await field.press('End');
		await field.pressSequentially(' bb ');
		await expect(add.getByRole('radio', { name: 'Task' })).toHaveAttribute('aria-checked', 'true');
		await expect(add.getByRole('radio')).toHaveCount(2);
		await field.fill('Book the hall tomorrow');
		await field.press('Enter');
		await expect(add.getByRole('status')).toContainText('Added to Personal');
		await add.getByRole('button', { name: 'Close' }).click();
		// the commands did their job and went: the title is what was written
		await expect(page.locator('[data-task] .title').filter({ hasText: 'Book the hall' })).toHaveText('Book the hall');
	});

	test('on Add, & and @ suggest the space’s projects and people', async ({ page }) => {
		await start(page);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Exams/ }).click();
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		const field = add.getByRole('textbox', { name: 'Task' });
		await add.getByRole('radio', { name: 'Task' }).click();
		await field.fill('');
		await field.pressSequentially('Read chapter 5 &th');
		const projects = add.getByRole('listbox', { name: 'Projects' });
		await expect(projects.getByRole('option')).toHaveText(['Thesis']);
		await field.press('Tab');
		await expect(field).toHaveValue('Read chapter 5 &Thesis ');
		await field.pressSequentially('@');
		await expect(add.getByRole('listbox', { name: 'People' }).getByRole('option').first()).toHaveText('You');
		// Enter, with nothing chosen with the arrows, adds the task as it is
		await field.pressSequentially('me');
		await field.press('Enter');
		await expect(add.getByRole('status')).toContainText('Added to University');
		await add.getByRole('button', { name: 'Close' }).click();
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Thesis/ }).click();
		const row = page.locator('[data-task]').filter({ hasText: 'Read chapter 5' });
		await expect(row.locator('.who.me')).toBeVisible();
	});

	test('the (i) of Add tells how to write there, with Pallino', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('button', { name: 'How to write here' }).click();
		const guide = page.getByRole('dialog', { name: 'How to write in Add' });
		await expect(guide.getByRole('heading', { name: 'Hi, I’m Pallino!' })).toBeVisible();
		await expect(guide.locator('svg.mascot')).toBeVisible();
		const kinds = guide.getByRole('article', { name: 'Another kind' });
		await expect(kinds).toContainText('tt');
		await expect(kinds).toContainText('nn');
		await expect(guide.getByRole('article', { name: 'Another space' })).toContainText('/u');
		await expect(guide.getByRole('article', { name: 'Another space' })).toContainText('/r');
		await page.keyboard.press('Escape');
		await expect(guide).toBeHidden();
		await expect(add).toBeVisible();
		await add.getByRole('textbox', { name: 'Task' }).press('Control+/');
		await expect(guide).toBeVisible();
		await guide.getByRole('button', { name: 'Close' }).click();
		await expect(guide).toBeHidden();
		await expect(add).toBeVisible();
	});

	test('a space of the sidebar closes, and stays closed', async ({ page }) => {
		await start(page);
		const tree = page.getByRole('navigation', { name: 'Main' }).getByRole('group', { name: 'Spaces and projects' });
		await tree.getByRole('button', { name: 'Close University' }).click();
		await expect(tree.getByRole('link', { name: /Thesis/ })).toHaveCount(0);
		await page.reload();
		await expect(tree.getByRole('link', { name: /Paperwork/ })).toBeVisible();
		await expect(tree.getByRole('link', { name: /Thesis/ })).toHaveCount(0);
		await tree.getByRole('button', { name: 'Open University' }).click();
		await expect(tree.getByRole('link', { name: /Thesis/ })).toBeVisible();
	});

	test('the space selector: S opens it, the arrows choose, Esc closes; the space stays at the next start', async ({ page }) => {
		await start(page);
		await page.keyboard.press('s');
		const spaces = page.getByRole('group', { name: 'Spaces', exact: true });
		await expect(spaces.getByRole('link', { name: /All spaces/ })).toBeFocused();
		await page.keyboard.press('Escape');
		await expect(spaces).toBeHidden();
		await page.keyboard.press('s');
		await page.keyboard.press('ArrowDown');
		await expect(spaces.getByRole('link', { name: /University/ })).toBeFocused();
		await page.keyboard.press('Enter');
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		// a note's page says no space: the one chosen stays
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Notes/ }).click();
		await page.locator('[data-folder]', { hasText: 'Thesis' }).click();
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await expect(page.getByRole('button', { name: 'Space: University' })).toBeVisible();
		// Tasks of the same place: the project of the folder opened
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Tasks/ }).click();
		await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
		await expect(page.getByRole('button', { name: 'Space: University' })).toBeVisible();
		await page.goto('/');
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
	});

	test('keeps everything after a reload', async ({ page }) => {
		await start(page);
		await addTasks(page, 'Water the plants');
		await expect(page.locator('[data-task]').filter({ hasText: 'Water the plants' })).toBeVisible();
		await page.reload();
		await expect(page.locator('[data-task]').filter({ hasText: 'Water the plants' })).toBeVisible();
	});
});

test.describe('Notes', () => {
	test('shows pinned notes first, and opens one', async ({ page }) => {
		await start(page);
		await page.getByRole('link', { name: /^Notes/ }).click();
		await expect(page.getByRole('heading', { name: 'Pinned' })).toBeVisible();
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		// no title over its text (since the phone's 0.20): it opens written, Live, its marks out of sight
		const note = page.getByRole('article', { name: 'Thesis ideas' });
		await expect(note.getByRole('heading', { name: 'Thesis ideas' })).toHaveCount(0);
		await expect(note.locator('.cm-live-highlight')).toHaveText('trade-offs');
		await expect(note.getByRole('button', { name: 'Lock: read only' })).toBeVisible();
		// locked, only read: the same editor, drawn as Live
		await lockNote(page);
		await expect(note.locator('.cm-live-highlight')).toHaveText('trade-offs');
	});

	test('a note opens as it was left, locked or written, Live or as Markdown; Rename gives it another name', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await lockNote(page);
		await page.reload();
		await expect(page.getByRole('button', { name: 'Unlock to write' })).toBeVisible();
		await expect(page.locator('.cm-content')).toHaveAttribute('contenteditable', 'false');
		// E unlocks it, where the cursor was
		await page.keyboard.press('e');
		await expect(page.locator('.cm-content')).toBeFocused();
		await markdownMode(page);
		await page.reload();
		await expect(page.locator('.cm-line').first()).toContainText('==two photos==');
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitemradio', { name: /^Live/ }).click();
		await expect(page.locator('.cm-live-highlight')).toHaveText('two photos');
		// out of the text, the marks are out of sight
		await page.keyboard.press('Escape');
		await expect(page.locator('.cm-line').first()).not.toContainText('==');

		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Rename' }).click();
		const rename = page.getByRole('dialog', { name: 'Rename note' });
		await expect(rename).toContainText('Left empty, it follows the text');
		await rename.getByLabel('Name').fill('Documents');
		await rename.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('article', { name: 'Documents' })).toBeVisible();
		await page.goto('/notes');
		await expect(page.getByRole('link', { name: 'Documents' })).toBeVisible();
	});

	test('ticks a to-do in the preview', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await lockNote(page);
		const box = page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' });
		await box.check();
		await page.reload();
		await expect(page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).toBeChecked();
	});

	test('ticks a to-do in Live, its box over its marks', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		const box = page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' });
		await expect(box).toHaveAttribute('aria-checked', 'false');
		await box.click();
		await expect(page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).toHaveAttribute('aria-checked', 'true');
		await lockNote(page);
		await expect(page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).toBeChecked();
	});

	test('edits a note in CodeMirror and saves it', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await unlockNote(page);
		const editor = page.locator('.cm-content');
		await editor.click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\n- [ ] Pay the fee **online**');
		await lockNote(page);
		await expect(page.getByRole('checkbox', { name: 'Pay the fee online' })).toBeVisible();
		await page.reload();
		await expect(page.getByRole('checkbox', { name: 'Pay the fee online' })).toBeVisible();
	});

	test('legacy paired links open just the primary note', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		const first = await page.locator('[data-note][aria-label="Thesis ideas"]').getAttribute('href');
		const second = await page.locator('[data-note][aria-label="Passport renewal"]').getAttribute('data-note');
		await page.goto(`${first}?with=${second}`);
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
		await expect(page.locator('article.pane')).toHaveCount(1);
		await expect(page.getByRole('separator', { name: 'Resize notes' })).toHaveCount(0);
	});

	test('adds a note from Add', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		// its text alone, in the editor of its page: its first heading leads, and names it
		await add.getByRole('textbox', { name: 'Note text' }).fill('# Reading list\n- Dune\n- [ ] The Left Hand of Darkness #books');
		await add.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('article', { name: 'Reading list' })).toBeVisible();
	});

	test('draws formulas as the phone does, half-written and chemistry too, never as errors; prices stay words', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add
			.getByRole('textbox', { name: 'Note text' })
			.fill('# Formulas\nLoss $x^2$, from $5 to $10\n\n$$\n\\frac{a}{b}\n$$\n\nBroken $\\frac{1}{$, $\\ce{H2O}$, $\\badcommand{x}$, $E = mc^2 \\tag{1}$');
		await add.getByRole('button', { name: 'Save' }).click();
		const note = page.getByRole('article', { name: 'Formulas' });
		// drawn in Live as in the preview, which is looked at here
		await expect(note.locator('.cm-live-math .katex-display')).toHaveCount(1);
		await lockNote(page);
		// five in the line, one on lines of its own: none left as written, none in KaTeX's error red
		await expect(note.locator('.katex')).toHaveCount(6);
		await expect(note.locator('.katex-display')).toHaveCount(1);
		await expect(note.locator('.inline .math:not(.drawn)')).toHaveCount(0);
		await expect(note.locator('.formula:not(.drawn)')).toHaveCount(0);
		await expect(note.locator('[style*="cc0000"]')).toHaveCount(0);
		await expect(note.getByText('from $5 to $10')).toBeVisible();
	});
});

test.describe('Notes, as on the phone', () => {
	test('"-" or "---" under a line leaves it a line, not a heading (no Setext)', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await markdownMode(page);
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\nWords\n-');
		const words = page.locator('.cm-line').filter({ hasText: /^Words$/ });
		// a heading would be drawn in a span of its own, larger
		await expect(words.locator('span')).toHaveCount(0);
		await page.keyboard.type('--');
		await expect(words.locator('span')).toHaveCount(0);
	});

	test('a mark typed over selected words goes around them, in the editor and in Add', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await markdownMode(page);
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\nmake this bold');
		await page.keyboard.press('Shift+ArrowLeft');
		for (let i = 0; i < 3; i++) await page.keyboard.press('Shift+ArrowLeft');
		// "*" twice: bold; the words stay selected
		await page.keyboard.type('**');
		await expect(page.locator('.cm-line').last()).toHaveText('make this **bold**');
		await page.keyboard.type('=');
		await expect(page.locator('.cm-line').last()).toHaveText('make this **==bold==**');
		await page.keyboard.press('Control+z');
		await expect(page.locator('.cm-line').last()).toHaveText('make this **bold**');
		// several lines: each one, after its list mark
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\n- milk\neggs');
		await page.keyboard.press('Shift+ArrowUp');
		await page.keyboard.press('Shift+Home');
		await page.keyboard.type('_');
		await expect(page.locator('.cm-line').nth(-2)).toHaveText('- _milk_');
		await expect(page.locator('.cm-line').last()).toHaveText('- _eggs_');
		await lockNote(page);
	});

	test('draws callouts in their kind\'s colour, with an icon; a folded one opens', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add
			.getByRole('textbox', { name: 'Note text' })
			.fill('# Callouts\n> [!TIP] Bring water\n> - a bottle\n\n> [!WARNING]- Careful\n> hidden at first\n\n> [!whatever]');
		await add.getByRole('button', { name: 'Save' }).click();
		const note = page.getByRole('article', { name: 'Callouts' });
		await lockNote(page);
		await expect(note.locator('[data-callout="tip"]')).toHaveClass(/tone-green/);
		await expect(note.locator('[data-callout="tip"]')).toContainText('Bring water');
		await expect(note.locator('[data-callout="tip"]')).toContainText('• a bottle');
		await expect(note.locator('[data-callout="tip"] svg')).toHaveCount(1);
		await expect(note.locator('[data-callout="whatever"]')).toHaveClass(/tone-blue/);
		await expect(note.locator('[data-callout="whatever"]')).toContainText('Whatever');
		const warning = note.locator('[data-callout="warning"]');
		await expect(warning).not.toContainText('hidden at first');
		await warning.getByRole('button', { name: /Careful/ }).click();
		await expect(warning).toContainText('hidden at first');
	});

	test('exports a note as PDF: a page of its own, whole, to the browser\'s print', async ({ page, context }) => {
		// the print dialog can't be driven: the page given to it is kept instead
		await context.addInitScript(() => {
			if (window.parent === window) return;
			window.print = () => {
				const top = window.parent as Window & { printed?: { title: string; text: string; formulas: number; callouts: number } };
				top.printed = {
					title: document.title,
					text: (document.body.textContent ?? '').replace(/\s+/g, ' '),
					formulas: document.querySelectorAll('.katex').length,
					callouts: document.querySelectorAll('.callout').length
				};
				setTimeout(() => window.dispatchEvent(new Event('afterprint')), 0);
			};
		});
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByRole('textbox', { name: 'Note text' }).fill('# Printable\nText with $x^2$ and **bold**\n\n> [!TIP]- Folded\n> shown on paper');
		await add.getByRole('button', { name: 'Save' }).click();
		await page.getByRole('article', { name: 'Printable' }).getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: /Export as PDF/ }).click();
		await expect.poll(() => page.evaluate(() => (window as Window & { printed?: unknown }).printed)).toBeTruthy();
		const printed = await page.evaluate(() => (window as Window & { printed?: { title: string; text: string; formulas: number; callouts: number } }).printed!);
		expect(printed.title).toBe('Printable');
		expect(printed.text).toContain('shown on paper');
		expect(printed.formulas).toBe(1);
		expect(printed.callouts).toBe(1);
		// the frame goes, and the tab has its title back
		await expect(page.locator('iframe')).toHaveCount(0);
		await expect(page).toHaveTitle(/Printable · Pallino/);
		// Ctrl P prints the note too, not the app around it
		await page.evaluate(() => delete (window as Window & { printed?: unknown }).printed);
		await page.keyboard.press('Control+p');
		await expect.poll(() => page.evaluate(() => (window as Window & { printed?: { title: string } }).printed?.title)).toBe('Printable');
	});

	test('Add keeps what was written until it is saved, even after a reload', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		let add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		const text = () => page.getByRole('dialog', { name: 'Add' }).getByRole('textbox', { name: 'Note text' });
		await text().fill('Half a thought\nNot finished');
		await page.keyboard.press('Escape');
		await expect(add).toBeHidden();
		await page.reload();
		await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
		await page.keyboard.press('n');
		add = page.getByRole('dialog', { name: 'Add' });
		await expect(text()).toContainText('Not finished');
		await add.getByRole('button', { name: 'Clear' }).click();
		await expect(text()).not.toContainText('Half a thought');
		await add.getByRole('button', { name: 'Undo clear' }).click();
		await expect(text()).toContainText('Half a thought');
		await add.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('article', { name: 'Half a thought' })).toBeVisible();
		await page.keyboard.press('n');
		await expect(text()).not.toContainText('Not finished');
	});

	test('Add makes tasks and notes, and Notes has no tabs of kinds', async ({ page }) => {
		await start(page);
		const main = page.getByRole('navigation', { name: 'Main' });
		// two sections, and no more
		await expect(main.locator('.section')).toHaveCount(2);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await expect(add.getByRole('radio')).toHaveText(['Task', 'Note']);
		await add.getByRole('button', { name: 'Close' }).click();

		await main.getByRole('link', { name: /^Notes/ }).click();
		await expect(page.getByText('7 notes · all spaces')).toBeVisible();
		await expect(page.locator('[data-note]')).toHaveCount(7);
		await expect(page.getByRole('button', { name: 'Bookmarks' })).toHaveCount(0);
		await expect(page.getByRole('button', { name: 'Lists' })).toHaveCount(0);
		// Pinned and With unchecked items are inside Filters, not in the header
		const filters = page.getByRole('group', { name: 'Filters' });
		await expect(filters.getByRole('button', { name: 'Pinned' })).toHaveCount(0);
		await expect(filters.getByRole('button', { name: 'With unchecked items' })).toHaveCount(0);
	});

	test('a space shows its inbox and projects as folders, or all its notes', async ({ page }) => {
		await start(page);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Notes/ }).click();
		await page.keyboard.press('s');
		await page.getByRole('group', { name: 'Spaces', exact: true }).getByRole('link', { name: /University/ }).click();
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		const menu = page.getByRole('button', { name: 'Notes menu' });
		const folders = page.locator('[data-folder]');
		await expect(folders).toHaveText([/Inbox/, /Thesis/, /Exams/]);
		await expect(page.locator('[data-note]')).toHaveCount(0);
		// a folder is its project's notes, without folders
		await folders.nth(1).click();
		await expect(page).toHaveURL(/project=/);
		await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
		await expect(folders).toHaveCount(0);
		await menu.click();
		await expect(page.getByRole('menuitem', { name: /folders|all notes/i })).toHaveCount(0);
		await page.keyboard.press('Escape');
		await page.goBack();
		// all the notes together, from the ⋯, kept for the next time
		await menu.click();
		await page.getByRole('menuitem', { name: 'Show all notes' }).click();
		await expect(folders).toHaveCount(0);
		await expect(page.locator('[data-note]').first()).toBeVisible();
		await page.reload();
		await expect(page.locator('[data-note]').first()).toBeVisible();
		await expect(folders).toHaveCount(0);
		await menu.click();
		await page.getByRole('menuitem', { name: 'Show as folders' }).click();
		await expect(folders.first()).toContainText('Inbox');
		// of all spaces, every note: no folders
		await page.goto('/notes');
		await expect(page.locator('[data-note]').first()).toBeVisible();
		await expect(folders).toHaveCount(0);
	});
});

test.describe('Spaces', () => {
	test('have a page of their own, out of the settings', async ({ page }) => {
		await start(page);
		await page.goto('/profile');
		await expect(page.getByRole('heading', { name: 'Your data' })).toBeVisible();
		await expect(page.locator('.panel').getByRole('heading', { name: /^(Spaces|Known locations)$/ })).toHaveCount(0);

		// from the selector, with the space chosen open; from the sidebar, all of them a line each
		await page.goto('/tasks');
		await page.getByRole('link', { name: 'Manage spaces' }).click();
		await expect(page.getByRole('heading', { name: 'Spaces', level: 1 })).toBeVisible();
		await expect(page.getByRole('article')).toHaveCount(3);
		await expect(page.getByLabel('Space name')).toHaveCount(0);
		await page.keyboard.press('s');
		await page.getByRole('group', { name: 'Spaces', exact: true }).getByRole('link', { name: /Personal/ }).click();
		await page.keyboard.press('s');
		await page.getByRole('link', { name: 'Manage spaces' }).click();
		await expect(page.getByLabel('Space name')).toHaveValue('Personal');
	});

	test('are renamed, coloured, moved and filled where they are written', async ({ page }) => {
		await start(page);
		const card = await openSpace(page, 'Personal');
		// a name another has isn't taken: the field has its own again
		await card.getByLabel('Space name').fill('Rotaract');
		await page.keyboard.press('Enter');
		await expect(page.getByText('Another space has that name')).toBeVisible();
		await expect(card.getByLabel('Space name')).toHaveValue('Personal');
		await card.getByLabel('Space name').fill('');
		await page.keyboard.press('Enter');
		await expect(page.getByText('A space needs a name')).toBeVisible();
		await expect(card.getByLabel('Space name')).toHaveValue('Personal');

		await card.getByRole('radio', { name: 'Teal' }).click();
		await expect(card.getByRole('radio', { name: 'Teal' })).toBeChecked();
		const add = card.getByRole('textbox', { name: 'Add a project' });
		await add.fill('Garden');
		await add.press('Enter');
		await expect(card.getByLabel('Project name')).toHaveCount(2);
		await expect(add).toHaveValue('');
		const person = card.getByRole('textbox', { name: 'Add a person' });
		await person.fill('Anna');
		await person.press('Enter');
		await expect(card.getByRole('button', { name: 'Edit Anna' })).toBeVisible();
		await expect(card).toContainText('2 projects · 1 person');
		// a project with a name there already is refused, and keeps its own
		await card.getByLabel('Project name').nth(1).fill('Paperwork');
		await page.keyboard.press('Enter');
		await expect(page.getByText('This space has a project with that name')).toBeVisible();
		await expect(card.getByLabel('Project name').nth(1)).toHaveValue('Garden');

		await card.getByRole('button', { name: 'Move up' }).click();
		await expect(page.getByRole('article').first()).toHaveAccessibleName('Personal');
		await page.reload();
		await expect(page.getByRole('article').first()).toHaveAccessibleName('Personal');
		// one made here opens here
		await page.getByRole('button', { name: 'New space' }).last().click();
		await page.getByRole('dialog', { name: 'New space' }).getByLabel('Name').fill('Home');
		await page.getByRole('dialog', { name: 'New space' }).getByRole('button', { name: 'Create' }).click();
		await expect(page.getByLabel('Space name')).toHaveValue('Home');
		await expect(page).toHaveURL(/\/spaces/);
	});
});

test.describe('Projects and the keyboard', () => {
	test('a project has the icon its name suggests, and another picked in its space', async ({ page }) => {
		await start(page);
		const uni = await openSpace(page, 'University');
		const icon = uni.getByRole('button', { name: 'Icon of Thesis' });
		await icon.click();
		const grid = uni.getByRole('radiogroup', { name: 'Icon of Thesis' });
		await expect(grid.getByRole('radio', { name: 'school' })).toHaveAttribute('aria-checked', 'true');
		await grid.getByRole('radio', { name: 'rocket' }).click();
		await expect(grid).toHaveCount(0);
		// a new one gets the one its name suggests
		const add = uni.getByRole('textbox', { name: 'Add a project' });
		await add.fill('Viaggio a Lisbona');
		await add.press('Enter');
		await uni.getByRole('button', { name: 'Icon of Viaggio a Lisbona' }).click();
		await expect(uni.getByRole('radio', { name: 'travel' })).toHaveAttribute('aria-checked', 'true');
		await page.keyboard.press('Escape');
		await page.reload();
		await (await openSpace(page, 'University')).getByRole('button', { name: 'Icon of Thesis' }).click();
		await expect(page.getByRole('radio', { name: 'rocket' })).toHaveAttribute('aria-checked', 'true');
	});

	test('a deleted project goes to the trash, and Undo gives it back to its tasks', async ({ page }) => {
		await start(page);
		const uni = await openSpace(page, 'University');
		await uni.getByRole('button', { name: 'Delete Thesis' }).click();
		await expect(uni.getByLabel('Project name')).toHaveCount(1);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(uni.getByLabel('Project name')).toHaveCount(2);
		await page.goto(`/tasks?today=${TODAY}`);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Thesis/ }).click();
		await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
		await expect(page.locator('[data-task]').first()).toBeVisible();
	});

	test('X completes the selected task and the next one is selected', async ({ page }) => {
		await start(page);
		await page.keyboard.press('j');
		const selected = page.locator('[data-task][aria-selected="true"]');
		await expect(selected).toContainText('Buy a birthday gift for Marta');
		await page.keyboard.press('x');
		await expect(selected).toContainText('Book venue for club meeting');
		await page.keyboard.press('Delete');
		await expect(page.locator('[data-task]').filter({ hasText: 'Book venue for club meeting' })).toHaveCount(0);
		await expect(selected).toHaveCount(1);
	});
});

test.describe('Themes', () => {
	test('grey frame and headers, the space’s colour on its marks; Fireworks brings it back, kept after a reload', async ({ page }) => {
		await start(page);
		await expect(page.locator('html')).toHaveAttribute('data-colour', 'low');
		await expect(page.locator('html')).toHaveAttribute('data-app-theme', 'pallino');
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		const pane = page.getByRole('article', { name: 'Thesis ideas' });
		const backdrop = await page.evaluate(() => {
			const probe = document.createElement('div');
			probe.style.background = 'var(--backdrop)';
			document.body.append(probe);
			const c = getComputedStyle(probe).backgroundColor;
			probe.remove();
			return c;
		});
		// Pallino's paper
		expect(backdrop).toBe('rgb(244, 238, 230)');
		await expect(pane).toHaveCSS('background-color', backdrop);
		// Pin is in ⋯ (0.23): the lock, lit when the note is only read, is in its colour as Pin was
		await pane.getByRole('button', { name: 'Lock: read only' }).click();
		await expect(pane.getByRole('button', { name: 'Unlock to write' })).toHaveCSS('background-color', 'rgb(47, 95, 208)');
		await page.goto('/profile');
		const themes = page.getByRole('radiogroup', { name: 'Theme' });
		await expect(themes.getByRole('radio', { name: 'Pallino' })).toHaveAttribute('aria-checked', 'true');
		// Material You is the phone's wallpaper's: not offered on a computer
		await expect(themes.getByRole('radio')).toHaveText(['Pallino', 'Typewriter', 'Fireworks', 'Dracula']);
		await themes.getByRole('radio', { name: 'Fireworks' }).click();
		await expect(page.locator('html')).toHaveAttribute('data-colour', 'extra');
		await page.reload();
		await expect(page.locator('html')).toHaveAttribute('data-colour', 'extra');
		await themes.getByRole('radio', { name: 'Pallino' }).click();
		await expect(page.locator('html')).toHaveAttribute('data-colour', 'low');
	});

	test('Fireworks puts the notes on a shade of their space', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		const card = page.locator('[data-note][aria-label="Thesis ideas"]');
		await expect(card).toHaveCSS('background-image', 'none');
		await fireworks(page);
		await page.goto('/notes');
		await expect(card).toHaveCSS('background-image', /linear-gradient/);
		await card.click();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toHaveCSS('background-image', /linear-gradient/);
	});

	test('a theme has its colours and typefaces, and notes the one chosen', async ({ page }) => {
		await start(page);
		const font = (v: string) =>
			page.evaluate((name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim(), v);
		expect(await font('--ui-font')).toContain('Inter Variable');
		await expect(page.getByRole('heading', { level: 1 })).toHaveCSS('font-family', /Literata Variable/);
		await page.goto('/profile');
		await page.getByRole('radiogroup', { name: 'Theme' }).getByRole('radio', { name: 'Typewriter' }).click();
		await expect(page.locator('html')).toHaveAttribute('data-app-theme', 'typewriter');
		await expect(page.locator('body')).toHaveCSS('font-family', /iA Writer Quattro/);
		await page.getByRole('radiogroup', { name: 'Note font' }).getByRole('radio', { name: 'Literata' }).click();
		await expect(page.locator('html')).toHaveAttribute('data-note-font', 'literata');
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Thesis ideas"]').click();
		await expect(page.locator('.preview, .cm-scroller').first()).toHaveCSS('font-family', /Literata Variable/);
		// kept for the first paint of the next visit, before the settings are read
		await page.reload();
		await expect(page.locator('html')).toHaveAttribute('data-app-theme', 'typewriter');
	});
});

test.describe('Everywhere', () => {
	test('searches tasks and notes', async ({ page }) => {
		await start(page);
		await page.keyboard.press('Control+k');
		const search = page.getByRole('dialog', { name: 'Search' });
		await search.getByRole('textbox', { name: 'Search' }).fill('passport');
		await expect(search.getByRole('option').first()).toContainText(/passport/i);
		await page.keyboard.press('Enter');
		await expect(page).toHaveURL(/\/(note|tasks)/);
	});

	test('a second tab uses the first one’s database', async ({ page, context }) => {
		await start(page);
		const other = await context.newPage();
		await other.goto(`/tasks?today=${TODAY}`);
		await expect(other.locator('[data-task]').filter({ hasText: 'Call the dentist' })).toBeVisible();
		await addTasks(other, 'Written from tab two');
		await expect(page.locator('[data-task]').filter({ hasText: 'Written from tab two' })).toBeVisible();
		// the first tab goes; the second becomes the leader and keeps working
		await page.close();
		await addTasks(other, 'After the leader left');
		await expect(other.locator('[data-task]').filter({ hasText: 'After the leader left' })).toBeVisible();
	});

	test('opens offline from the cache', async ({ page, context, browserName }) => {
		test.skip(browserName !== 'chromium', 'context.setOffline with a service worker is reliable in Chromium');
		await start(page);
		await page.waitForFunction(() => navigator.serviceWorker?.controller != null || navigator.serviceWorker?.ready.then(() => true), null, { timeout: 15_000 });
		await page.reload();
		await page.waitForFunction(() => navigator.serviceWorker.controller != null, null, { timeout: 15_000 });
		await context.setOffline(true);
		await page.reload();
		await expect(page.locator('[data-task]').filter({ hasText: 'Call the dentist' })).toBeVisible();
		await context.setOffline(false);
	});
});
