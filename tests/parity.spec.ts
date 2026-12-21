import { expect, test } from '@playwright/test';
import { openSpace, start, TODAY } from './helpers';

/* What the web does as the phone does (the Android app is the reference where the two differed). */

test.describe('As on the phone', () => {
	test('a backup is added, not put in place of what is here: the demo twice adds nothing the second time', async ({ page }) => {
		await start(page);
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
		await page.goto('/profile');
		await page.getByRole('button', { name: 'Add the demo' }).click();
		await page.getByRole('dialog', { name: 'Add the demo?' }).getByRole('button', { name: 'Add the demo' }).click();
		await expect(page.getByText('Added 0 tasks and 0 notes')).toBeVisible();
		await page.goto(`/tasks?today=${TODAY}`);
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
	});

	test('deleting a note asks first', async ({ page }) => {
		await start(page);
		await page.goto(`/notes?today=${TODAY}`);
		await page.locator('[data-note][aria-label="Thesis ideas"]').first().click();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		const ask = page.getByRole('dialog', { name: 'Delete “Thesis ideas”?' });
		await expect(ask).toBeVisible();
		await ask.getByRole('button', { name: 'Cancel' }).click();
		await expect(ask).toBeHidden();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		await ask.getByRole('button', { name: 'Delete' }).click();
		await expect(page.getByText('Deleted “Thesis ideas”')).toBeVisible();
	});

	test('a space deleted with Move and delete gives its tasks to the other space, its projects joining by name', async ({ page }) => {
		await start(page);
		const card = await openSpace(page, 'Rotaract');
		const add = card.getByRole('textbox', { name: 'Add a project' });
		await add.fill('Paperwork');
		await add.press('Enter');
		await expect(card.getByLabel('Project name')).toHaveCount(2);
		await card.getByRole('button', { name: 'Delete Rotaract' }).click();
		const ask = page.getByRole('dialog', { name: 'Delete Rotaract' });
		await expect(ask.getByRole('radio', { name: 'Move to another space' })).toBeChecked();
		await expect(ask.getByText('Paperwork moves to University')).toBeVisible();
		await ask.getByLabel('Move its tasks, notes and projects to').selectOption({ label: 'Personal' });
		await expect(ask.getByText('Charity dinner moves to Personal')).toBeVisible();
		await expect(ask.getByText('Paperwork joins “Paperwork” in Personal')).toBeVisible();
		await ask.getByRole('button', { name: 'Move and delete' }).click();
		await expect(page.getByText('Deleted “Rotaract”')).toBeVisible();
		await expect(page.getByRole('link', { name: 'Personal' })).toContainText('2 projects');
		await page.goto(`/tasks?today=${TODAY}`);
		await expect(page.getByText('16 open · all spaces')).toBeVisible();
	});

	test('deleting a space fits a narrow phone, cancels safely and only trashes contents by explicit choice', async ({ page }) => {
		await page.setViewportSize({ width: 320, height: 640 });
		await start(page);
		const card = await openSpace(page, 'Rotaract');
		const project = 'Conference'.repeat(6);
		await card.getByLabel('Project name').fill(project);
		await card.getByLabel('Project name').press('Enter');
		await expect(card.getByRole('button', { name: `Icon of ${project}` })).toBeVisible();
		const remove = card.getByRole('button', { name: 'Delete Rotaract' });
		const ask = page.getByRole('dialog', { name: 'Delete Rotaract' });
		await remove.click();
		await expect(ask.getByText(`${project} moves to University`)).toBeVisible();
		expect(await ask.locator('.content').evaluate((el) => el.scrollWidth <= el.clientWidth)).toBe(true);
		const trash = ask.getByRole('radio', { name: 'Send to Trash' });
		await trash.check();
		await expect(ask.getByRole('combobox')).toBeHidden();
		await ask.getByRole('button', { name: 'Cancel' }).click();
		await expect(ask).toBeHidden();
		await remove.click();
		await expect(ask.getByRole('button', { name: 'Delete everything' })).toHaveCount(0);
		await trash.check();
		await ask.getByRole('button', { name: 'Delete everything' }).click();
		await expect(page).toHaveURL('/spaces');
		const restored = page.getByRole('link', { name: 'Rotaract: settings' });
		await expect(restored).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await restored.click();
		await expect(card.getByRole('button', { name: `Icon of ${project}` })).toBeVisible();
	});

	test('a person of a space gets a role', async ({ page }) => {
		await start(page);
		const card = await openSpace(page, 'Rotaract');
		const first = card.getByRole('button', { name: /^Edit / }).first();
		const name = (await first.getAttribute('aria-label'))!.replace(/^Edit /, '');
		await first.click();
		const sheet = page.getByRole('dialog', { name });
		await sheet.getByLabel('Role in this space').fill('Treasurer');
		await sheet.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('button', { name: `Edit ${name}` }).first()).toContainText('Treasurer');
	});

	test('search remembers the last three searches', async ({ page }) => {
		await start(page);
		await page.keyboard.press('Control+k');
		const search = page.getByRole('combobox', { name: 'Search' });
		await search.fill('dentist');
		await expect(page.getByRole('listbox', { name: 'Results' }).getByRole('option').first()).toContainText('Call the dentist');
		await search.press('Enter');
		// Enter opens what answers the words typed, even a moment ago: the dentist's task, not an earlier result
		await expect(search).toBeHidden();
		await expect(page.getByRole('article', { name: 'Call the dentist' })).toBeVisible();
		await page.keyboard.press('Escape');
		await page.keyboard.press('Control+k');
		await expect(page.getByLabel('Recent').getByRole('button', { name: 'dentist' })).toBeVisible();
	});

	test('a footnote is the words it is written with', async ({ page }) => {
		await start(page, false);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByRole('textbox', { name: 'Note text' }).fill('A claim[^1]\n\n[^1]: the source');
		await add.getByRole('button', { name: 'Save' }).click();
		// saved: the app opens the note (a reload before that is stability.spec.ts's)
		await expect(page).toHaveURL(/\/note\//);
		await page.goto(`/notes?today=${TODAY}`);
		await page.locator('[data-note]').first().click();
		// in the note: its card, under it, has the same words
		const note = page.locator('.pane');
		await expect(note.getByText('[^1]: the source')).toBeVisible();
		await expect(note.getByText('A claim[^1]')).toBeVisible();
	});
});

test.describe('Search', () => {
	test('Enter right after the last key opens what answers it, not what answered the words before', async ({ page }) => {
		await start(page);
		await page.keyboard.press('Control+k');
		const field = page.getByRole('combobox', { name: 'Search' });
		// the results of an empty search are there: the first one is a pinned note
		await expect(page.getByRole('listbox', { name: 'Results' }).getByRole('option').first()).toBeVisible();
		await field.pressSequentially('dentist', { delay: 0 });
		await field.press('Enter');
		await expect(page.getByRole('article', { name: 'Call the dentist' })).toBeVisible();
	});
});

test.describe('A note’s page', () => {
	test('chooses the note’s project among those of its space, or none', async ({ page }) => {
		await start(page);
		await page.goto('/notes?view=all');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		const crumbs = page.getByRole('navigation', { name: 'Note path' });
		await expect(crumbs).toHaveText(/Personal.*Paperwork.*Passport renewal/);
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByLabel('Project', { exact: true }).selectOption({ label: 'No project' });
		await expect(crumbs).toHaveText(/Personal.*Loose.*Passport renewal/);
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByLabel('Project', { exact: true }).selectOption({ label: 'Paperwork' });
		await expect(crumbs).toHaveText(/Personal.*Paperwork/);
		await page.reload();
		await expect(crumbs).toHaveText(/Personal.*Paperwork/);
	});

	test('the bar over it leads to its project and to its space', async ({ page }) => {
		await start(page);
		await page.goto('/notes?view=all');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		const crumbs = page.getByRole('navigation', { name: 'Note path' });
		await expect(crumbs.locator('[aria-current="location"]')).toHaveText('Passport renewal');
		await crumbs.getByRole('link', { name: 'Paperwork' }).click();
		await expect(page.getByRole('heading', { name: 'Paperwork', level: 1 })).toBeVisible();
		await expect(page.locator('[data-note][aria-label="Passport renewal"]')).toBeVisible();
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await crumbs.getByRole('link', { name: 'Personal' }).click();
		await expect(page.getByRole('heading', { name: 'Personal', level: 1 })).toBeVisible();
		// the space: its Inbox and projects, as folders
		await expect(page.locator('[data-folder]').filter({ hasText: 'Paperwork' })).toBeVisible();
	});
});
