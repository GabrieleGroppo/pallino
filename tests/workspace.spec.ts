import { expect, test } from '@playwright/test';
import { CALENDAR_ENABLED, PHONE_TASK_VIEWS_ENABLED } from '../src/lib/ui/navigation';
import { showTasksAs, start, TODAY } from './helpers';

test('Home opens tasks and notes, and switching sections keeps the project', async ({ page }) => {
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page);
	await page.getByRole('link', { name: 'Home' }).click();
	await expect(page.getByRole('navigation', { name: 'Home path' }).locator('[aria-current]')).toHaveText('~');
	await expect(page.locator('[data-folder]')).toHaveText([/Tasks/, /Notes/, /Spaces.*3 spaces/]);
	await page.getByRole('button', { name: 'Add', exact: true }).click();
	const add = page.getByRole('dialog', { name: 'Add' });
	await expect(add.getByRole('radio')).toHaveText(['Task', 'Note']);
	await add.getByRole('button', { name: 'Close' }).click();
	const today = page.getByRole('region', { name: 'Today' });
	await expect(today.getByRole('link', { name: /Call the dentist/ })).toBeVisible();
	const recent = page.getByRole('region', { name: 'Recent notes' });
	await recent.getByRole('link', { name: 'Thesis ideas' }).click();
	await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
	await page.getByRole('link', { name: 'Tasks', exact: true }).click();
	const taskPath = page.getByRole('navigation', { name: 'Task path' });
	await expect(taskPath.locator('[aria-current]')).toHaveText('Thesis');
	const taskUrl = new URL(page.url());
	await showTasksAs(page, 'Board');
	await expect(page.getByRole('region', { name: 'Task board', exact: true })).toBeVisible();
	if (CALENDAR_ENABLED) {
		await showTasksAs(page, 'Calendar');
		await expect(page.getByRole('region', { name: 'Calendar', exact: true })).toBeVisible();
	}
	await showTasksAs(page, 'List');
	await expect(page.getByRole('button', { name: /sidebar/i })).toHaveCount(0);
	await expect(taskPath.getByRole('link', { name: 'University' })).toBeVisible();
	await page.getByRole('link', { name: 'Notes', exact: true }).click();
	expect(new URL(page.url()).search).toBe(taskUrl.search);
	await expect(page.getByRole('navigation', { name: 'Note path' }).locator('[aria-current]')).toHaveText('Thesis');
});

test('Home and the task views work on a phone', async ({ page }) => {
	await page.setViewportSize({ width: 390, height: 844 });
	await start(page);
	const nav = page.getByRole('navigation', { name: 'Main' });
	await nav.getByRole('link', { name: 'Home' }).click();
	await expect(page.getByRole('heading', { name: 'Home', level: 1 })).toBeVisible();
	await nav.getByRole('link', { name: 'Tasks' }).click();
	if (PHONE_TASK_VIEWS_ENABLED) {
		await showTasksAs(page, 'Timeline');
		await expect(page.getByRole('region', { name: 'Timeline', exact: true })).toBeVisible();
	} else {
		await expect(page.locator('[data-task]').first()).toBeVisible();
	}
	expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390);
	await nav.getByRole('link', { name: 'Notes' }).click();
	await expect(page.getByRole('heading', { name: 'Notes', level: 1 })).toBeVisible();
});

test('Task folders and the editable path lead to the same projects', async ({ page }) => {
	await start(page);
	const folders = page.locator('[data-folder]');
	await folders.filter({ hasText: 'University' }).click();
	await expect(folders).toHaveText([/Loose/, /Thesis/, /Exams/]);
	await folders.filter({ hasText: 'Thesis' }).click();
	await expect(page).toHaveURL(/project=/);
	const taskUrl = new URL(page.url());
	await page.getByRole('link', { name: 'Up one level' }).click();
	await expect(folders.first()).toContainText('Loose');
	await page.keyboard.press('Alt+ArrowUp');
	await expect(folders.first()).toContainText('University');
	await page.getByRole('button', { name: 'Go to folder' }).click();
	const path = page.getByRole('combobox', { name: 'Folder path' });
	await expect(path).toHaveValue('~/tasks/');
	await path.fill('~/notes/university/');
	await page.getByRole('option', { name: '~/notes/University/Thesis/' }).click();
	await expect(page).toHaveURL('/notes' + taskUrl.search);
	await page.keyboard.press('Alt+l');
	await expect(path).toHaveValue('~/notes/University/Thesis/');
	await path.fill('unknown');
	await expect(page.getByText('No matching folders')).toBeVisible();
	await path.press('Escape');
	await expect(path).toBeHidden();
	await page.getByRole('button', { name: 'Go to folder' }).click();
	await path.fill('~/task/university/thesis');
	await path.press('Enter');
	await expect(page).toHaveURL(taskUrl.href);
});

test('Top bar shows Pallino logo on desktop and lists notes only inside their containing folder', async ({ page }) => {
	await start(page);
	// Pallino brand link is visible on desktop outside Home and navigates to Home
	const brand = page.getByRole('link', { name: 'Pallino', exact: true });
	await expect(brand).toBeVisible();
	await brand.click();
	await expect(page).toHaveURL('/home');

	// Outside a leaf notes folder, note names do not appear in the path dropdown
	await page.goto('/notes');
	await expect(page.getByRole('heading', { name: 'Notes', level: 1 })).toBeVisible();
	await page.getByRole('button', { name: 'Go to folder' }).click();
	const path = page.getByRole('combobox', { name: 'Folder path' });
	const list = page.getByRole('listbox', { name: 'Matching folders' });
	await expect(list.getByRole('option', { name: /Thesis ideas/ })).toHaveCount(0);
	await path.fill('~/notes/University/');
	await expect(list.getByRole('option', { name: /Loose\/$/ })).toBeVisible();
	await expect(list.getByRole('option', { name: /Thesis ideas/ })).toHaveCount(0);

	// Inside the containing folder (~/notes/University/Thesis/), its notes appear and open directly
	await list.getByRole('option', { name: '~/notes/University/Thesis/' }).click();
	await expect(page.getByRole('heading', { name: 'Thesis', level: 1 })).toBeVisible();
	await page.keyboard.press('Alt+l');
	await expect(path).toHaveValue('~/notes/University/Thesis/');
	await expect(list.getByRole('option', { name: '~/notes/University/Thesis/Thesis ideas' })).toBeVisible();
	await list.getByRole('option', { name: '~/notes/University/Thesis/Thesis ideas' }).click();
	await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();

	// While viewing a note, opening the path bar still lists sibling notes in its folder, and hides them when going up
	await page.keyboard.press('Alt+l');
	await expect(path).toHaveValue('~/notes/University/Thesis/');
	await expect(list.getByRole('option', { name: '~/notes/University/Thesis/Thesis ideas' })).toBeVisible();
	await path.fill('~/notes/University/');
	await expect(list.getByRole('option', { name: /Thesis ideas/ })).toHaveCount(0);
});

test('Tab switches search mode in the path bar, preserving each draft and the filters', async ({ page }) => {
	await start(page);
	const path = page.getByRole('combobox', { name: 'Folder path' });
	const search = page.getByRole('combobox', { name: 'Search' });
	const bar = page.getByRole('navigation', { name: 'Task path' });
	await page.keyboard.press('Tab');
	await expect(search).toBeFocused();
	await expect(bar).toContainText('>');
	await search.fill('passport');
	await bar.getByRole('radio', { name: 'Notes' }).click();
	await bar.getByRole('radio', { name: 'University' }).click();
	await expect(bar.getByText('Nothing found.')).toBeVisible();
	await bar.getByRole('radio', { name: 'Personal' }).click();
	await expect(bar.getByRole('option').first()).toContainText('Passport renewal');
	await search.press('Tab');
	await expect(path).toHaveValue('~/tasks/');
	await path.fill('~/spaces/uni');
	await path.press('Tab');
	await expect(search).toHaveValue('passport');
	await expect(bar.getByRole('radio', { name: 'Personal' })).toBeChecked();
	await search.press('Tab');
	await expect(path).toHaveValue('~/spaces/uni');
	await path.press('Tab');
	await search.press('Enter');
	await expect(page.getByRole('article', { name: 'Passport renewal' })).toBeVisible();
	await page.getByRole('button', { name: 'Search', exact: true }).click();
	await search.press('Escape');
	await expect(search).toBeHidden();
	await expect(page.getByRole('article', { name: 'Passport renewal' })).toBeVisible();
	// back on the bar's button, Tab goes on through the page: no trap
	await expect(page.getByRole('button', { name: 'Go to folder' })).toBeFocused();
	await page.keyboard.press('Tab');
	await expect(search).toBeHidden();
	await expect(page.getByRole('button', { name: 'Go to folder' })).not.toBeFocused();
});

test('Space paths lead to one editable space, its index and the root', async ({ page }) => {
	await start(page);
	const path = page.getByRole('combobox', { name: 'Folder path' });
	await page.keyboard.press('Alt+l');
	await path.fill('/spaces');
	const folders = page.getByRole('listbox', { name: 'Matching folders' });
	await expect(folders.getByRole('option')).toHaveText(['~/spaces/', '~/spaces/University/', '~/spaces/Personal/', '~/spaces/Rotaract/']);
	await path.press('Enter');
	await expect(page).toHaveURL('/spaces');
	await page.keyboard.press('Alt+l');
	await path.fill('~/spaces/university');
	await path.press('Enter');
	const name = page.getByLabel('Space name');
	await expect(name).toHaveValue('University');
	const url = page.url();
	await name.fill('Design studio');
	await name.press('Enter');
	const bar = page.getByRole('navigation', { name: 'Space path' });
	await expect(bar.locator('[aria-current]')).toHaveText('Design studio');
	await page.reload();
	await expect(page).toHaveURL(url);
	await expect(name).toHaveValue('Design studio');
	await page.keyboard.press('Alt+l');
	await expect(path).toHaveValue('~/spaces/Design studio/');
	await path.fill('/spaces/Personal/');
	await path.press('Enter');
	await expect(name).toHaveValue('Personal');
	await page.keyboard.press('Alt+ArrowUp');
	await expect(page.getByRole('link', { name: 'Design studio' })).toBeVisible();
	await page.keyboard.press('Alt+l');
	await path.fill('/');
	await path.press('Enter');
	await expect(page).toHaveURL('/home');
	await page.keyboard.press('/');
	await expect(page.getByRole('combobox', { name: 'Search' })).toBeFocused();
});

test('Home opens and edits a task in place, completes it and supports Undo', async ({ page }) => {
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page);
	await page.getByRole('link', { name: 'Home' }).click();
	const today = page.getByRole('region', { name: 'Today' });
	await today.getByRole('link', { name: /Call the dentist/ }).click();
	const detail = page.getByRole('dialog', { name: 'Call the dentist' });
	await expect(detail).toBeVisible();
	await expect(page).toHaveURL('/home');
	await detail.getByRole('button', { name: 'Edit task' }).click();
	const editor = page.getByRole('dialog', { name: 'Edit task' });
	await editor.getByLabel('Title').fill('Call the dentist again');
	await editor.getByRole('button', { name: 'Save' }).click();
	await expect(detail.getByRole('heading', { name: 'Call the dentist again' })).toBeVisible();
	await page.keyboard.press('Escape');
	await expect(detail).toBeHidden();
	const tick = today.getByRole('button', { name: 'Complete “Call the dentist again”' });
	await tick.click();
	await expect(tick).toBeHidden();
	await expect(page.getByRole('dialog')).toHaveCount(0);
	await expect(page).toHaveURL('/home');
	await page.getByRole('button', { name: 'Undo' }).click();
	await expect(tick).toBeVisible();
});

test('Home on a computer shows what is chosen, kept after a reload', async ({ page }) => {
	await start(page);
	await page.goto(`/home?today=${TODAY}`);
	const parts = page.getByRole('region');
	const folders = page.locator('[data-folder]');
	const choose = page.getByRole('button', { name: 'Choose what to show' });
	const sheet = page.getByRole('dialog', { name: 'Home shows' });
	const change = async (...names: string[]) => {
		await choose.first().click();
		for (const name of names) await sheet.getByRole('switch', { name }).click();
		await sheet.getByRole('button', { name: 'Done' }).click();
		await expect(sheet).toBeHidden();
	};
	await expect(folders).toHaveCount(3);
	await expect(parts.getByRole('heading')).toHaveText([/^Today/, 'Recent notes']);

	await change('Folders', 'Coming up', 'Notes to finish');
	await expect(folders).toHaveCount(0);
	// the tasks on the left, the notes on the right
	await expect(parts.getByRole('heading')).toHaveText([/^Today/, /^Coming up/, 'Recent notes', 'Notes to finish']);
	await page.reload();
	await expect(parts.getByRole('heading')).toHaveText([/^Today/, /^Coming up/, 'Recent notes', 'Notes to finish']);
	const today = (await parts.nth(0).boundingBox())!;
	const recent = (await parts.nth(2).boundingBox())!;
	expect(recent.y).toBe(today.y);
	expect(recent.x).toBeGreaterThan(today.x + today.width);
	await parts.nth(1).getByRole('link', { name: 'Open Tasks' }).click();
	await expect(page.getByRole('button', { name: 'Next 7 days' })).toHaveAttribute('aria-pressed', 'true');

	// one switch right after another, faster than they are written: none is lost
	await page.goto(`/home?today=${TODAY}`);
	await choose.first().click();
	const flip = () =>
		sheet.evaluate((s) => {
			for (const name of ['Overdue', 'Coming up', 'Recent notes', 'Overdue', 'Coming up', 'Overdue']) s.querySelector<HTMLInputElement>(`[aria-label="${name}"]`)!.click();
		});
	await flip();
	const now = async () => {
		await expect(sheet.getByRole('switch', { name: 'Overdue' })).toBeChecked();
		await expect(sheet.getByRole('switch', { name: 'Coming up' })).toBeChecked();
		await expect(sheet.getByRole('switch', { name: 'Recent notes' })).not.toBeChecked();
		await sheet.getByRole('button', { name: 'Done' }).click();
		await expect(parts.getByRole('heading')).toHaveText([/^Today/, /^Coming up/, 'Notes to finish']);
	};
	await now();
	await page.waitForTimeout(500);
	await page.reload();
	await choose.first().click();
	await now();
	await change('Overdue', 'Recent notes');

	// nothing at all is a choice too, and says how to change it
	await change('Today', 'Coming up', 'Recent notes', 'Notes to finish');
	await expect(page.getByText('Home has nothing chosen to show.')).toBeVisible();
	await page.reload();
	await expect(page.getByText('Home has nothing chosen to show.')).toBeVisible();
	await change('Folders');
	await expect(folders).toHaveCount(3);
});

test('Home on a phone confirms completion of subtasks and restores them with Undo', async ({ page }) => {
	await page.setViewportSize({ width: 390, height: 844 });
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page);
	await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Home' }).click();
	const today = page.getByRole('region', { name: 'Today' });
	const tick = today.getByRole('button', { name: 'Complete “Finalize charity dinner menu”' });
	await tick.click();
	const confirm = page.getByRole('dialog', { name: 'Complete its subtasks too?' });
	await confirm.getByRole('button', { name: 'Cancel' }).click();
	await tick.click();
	await confirm.getByRole('button', { name: 'Complete all' }).click();
	await expect(tick).toBeHidden();
	await page.getByRole('button', { name: 'Undo' }).click();
	await today.getByRole('link', { name: /Finalize charity dinner menu/ }).click();
	const detail = page.getByRole('dialog', { name: 'Finalize charity dinner menu' });
	await expect(detail).toContainText('Subtasks · 0/3');
	await detail.getByRole('button', { name: 'Back to tasks' }).click();
	await expect(tick).toBeVisible();
	await expect(page).toHaveURL('/home');
	expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBe(390);
});
