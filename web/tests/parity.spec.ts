import { expect, test } from '@playwright/test';
import { noteRow, openSpace, start, TODAY } from './helpers';

/* What the web does as the phone does (the Android app is the reference where the two differed). */

const toDo = '12';

test('a backup is added, not put in place of what is here: the demo twice adds nothing the second time', async ({ page }) => {
	await start(page);
	const all = page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^All spaces/ });
	await expect(all).toContainText(toDo);
	await page.goto('/profile');
	await page.getByRole('button', { name: 'Add the demo' }).click();
	await page.getByRole('dialog', { name: 'Add the demo?' }).getByRole('button', { name: 'Add the demo' }).click();
	await expect(page.getByText('Added 0 tasks and 0 notes')).toBeVisible();
	await expect(all).toContainText(toDo);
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
	await expect(page.getByRole('main').getByRole('link', { name: /^Personal/ })).toContainText('6 to do · 5 notes · 2 projects');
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
	const restored = page.getByRole('main').getByRole('link', { name: /^Rotaract/ });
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

test('a note is put in one project of its space, or in none', async ({ page }) => {
	await start(page);
	await openSpace(page, 'Personal').then(async (card) => {
		const add = card.getByRole('textbox', { name: 'Add a project' });
		await add.fill('Trips');
		await add.press('Enter');
		await expect(card.getByLabel('Project name')).toHaveCount(2);
	});
	await page.goto(`/notes?today=${TODAY}`);
	await noteRow(page, 'Passport renewal').click();
	const project = page.getByRole('button', { name: /^Project: / });
	await expect(project).toHaveAccessibleName('Project: #Paperwork, in Personal');
	const choose = async (name: string) => {
		await project.click();
		await page.getByRole('menu', { name: 'Project' }).getByRole('menuitemradio', { name }).click();
		await expect(page.getByRole('menu', { name: 'Project' })).toHaveCount(0);
	};
	await choose('#Trips');
	await expect(project).toHaveAccessibleName('Project: #Trips, in Personal');
	await choose('No project');
	await expect(project).toHaveAccessibleName('Project: none, in Personal');
	await choose('#Trips');
	await expect(project).toHaveAccessibleName('Project: #Trips, in Personal');
	await page.reload();
	await expect(project).toHaveAccessibleName('Project: #Trips, in Personal');
	await page.goto('/notes');
	await expect(noteRow(page, 'Passport renewal')).toContainText('#Trips');
});

test('a note goes to another space with its tasks, and Undo brings it back', async ({ page }) => {
	await start(page);
	await page.goto(`/notes?today=${TODAY}`);
	await noteRow(page, 'Passport renewal').click();
	const [space, project] = [/^Space: /, /^Project: /].map((name) => page.getByRole('button', { name }));
	await expect(space).toHaveAccessibleName('Space: Personal');
	await space.click();
	const menu = page.getByRole('menu', { name: 'Space' });
	await expect(menu.getByRole('menuitemradio', { name: 'Personal' })).toBeChecked();
	await menu.getByRole('menuitemradio', { name: 'University' }).click();
	await expect(menu).toHaveCount(0);
	await expect(space).toHaveAccessibleName('Space: University');
	await expect(project).toHaveAccessibleName('Project: none, in University');
	await expect(page.getByText('Moved to University with its task', { exact: true })).toBeVisible();
	// its projects are those of the space it is in now
	await project.click();
	await expect(page.getByRole('menu', { name: 'Project' }).getByRole('menuitemradio', { name: '#Paperwork' })).toHaveCount(0);
	await page.keyboard.press('Escape');
	await page.getByRole('button', { name: 'Undo' }).click();
	await expect(project).toHaveAccessibleName('Project: #Paperwork, in Personal');
	await space.click();
	await menu.getByRole('menuitemradio', { name: 'University' }).click();
	await expect(space).toHaveAccessibleName('Space: University');
	await page.reload();
	await expect(space).toHaveAccessibleName('Space: University');
});
