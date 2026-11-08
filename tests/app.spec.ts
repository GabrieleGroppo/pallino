import { expect, test } from '@playwright/test';
import { TODAY, start } from './helpers';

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

	test('adds a task from what is written, with its chips', async ({ page }) => {
		await start(page);
		const field = page.getByPlaceholder(/Add a task/);
		await field.fill('Call the notary tomorrow at 5pm !!! #docs');
		await expect(page.getByLabel('What Pallino reads')).toContainText('Tomorrow · 5pm');
		await expect(page.getByLabel('What Pallino reads')).toContainText('!!! Urgent');
		await field.press('Enter');
		const row = page.locator('[data-task]').filter({ hasText: 'Call the notary' });
		await expect(row).toContainText('5:00 PM');
		await expect(row).toContainText('#docs');
		await expect(page.getByText('17 open · all spaces')).toBeVisible();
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

	test('filters: today, and a space from the sidebar', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Today', exact: true }).click();
		await expect(page.getByRole('listbox', { name: 'Tasks' }).getByRole('heading', { name: /Inbox/ })).toBeHidden();
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Rotaract/ }).click();
		await expect(page.getByRole('heading', { name: 'Rotaract', level: 1 })).toBeVisible();
	});

	test('keeps everything after a reload', async ({ page }) => {
		await start(page);
		await page.getByPlaceholder(/Add a task/).fill('Water the plants');
		await page.getByPlaceholder(/Add a task/).press('Enter');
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
		await page.locator('[data-note]').filter({ hasText: 'Thesis ideas' }).click();
		const note = page.getByRole('article', { name: 'Thesis ideas' });
		await expect(note.getByRole('heading', { name: 'Thesis ideas' })).toBeVisible();
		await expect(note.locator('.hl')).toHaveText('trade-offs');
	});

	test('ticks a to-do in the preview', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Thesis ideas' }).click();
		const box = page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' });
		await box.check();
		await page.reload();
		await expect(page.getByRole('checkbox', { name: 'Ask Prof. Rossi about datasets' })).toBeChecked();
	});

	test('edits a note in CodeMirror and saves it', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		const editor = page.locator('.cm-content');
		await expect(editor).toBeVisible();
		await editor.click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\n- [ ] Pay the fee **online**');
		await page.getByRole('button', { name: 'Done' }).click();
		await expect(page.getByRole('checkbox', { name: 'Pay the fee online' })).toBeVisible();
		await page.reload();
		await expect(page.getByRole('checkbox', { name: 'Pay the fee online' })).toBeVisible();
	});

	test('two notes side by side', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Thesis ideas' }).click();
		await page.getByRole('button', { name: 'Side by side' }).click();
		await page.getByRole('dialog', { name: 'Open a note side by side' }).getByRole('button', { name: /Algorithms – midterm topics/ }).click();
		await expect(page.getByRole('article', { name: 'Thesis ideas' })).toBeVisible();
		await expect(page.getByRole('article', { name: 'Algorithms – midterm topics' })).toBeVisible();
		await expect(page.getByRole('separator', { name: 'Resize notes' })).toBeVisible();
	});

	test('adds a note from Add', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByLabel('Title').fill('Reading list');
		await add.getByLabel('Text').fill('- Dune\n- [ ] The Left Hand of Darkness #books');
		await add.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('article', { name: 'Reading list' })).toBeVisible();
	});

	test('draws formulas as the phone does, half-written and chemistry too, never as errors; prices stay words', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByLabel('Title').fill('Formulas');
		await add
			.getByLabel('Text')
			.fill('Loss $x^2$, from $5 to $10\n\n$$\n\\frac{a}{b}\n$$\n\nBroken $\\frac{1}{$, $\\ce{H2O}$, $\\badcommand{x}$, $E = mc^2 \\tag{1}$');
		await add.getByRole('button', { name: 'Save' }).click();
		const note = page.getByRole('article', { name: 'Formulas' });
		// five in the line, one on lines of its own: none left as written, none in KaTeX's error red
		await expect(note.locator('.katex')).toHaveCount(6);
		await expect(note.locator('.katex-display')).toHaveCount(1);
		await expect(note.locator('.inline .math:not(.drawn)')).toHaveCount(0);
		await expect(note.locator('.formula:not(.drawn)')).toHaveCount(0);
		await expect(note.locator('[style*="cc0000"]')).toHaveCount(0);
		await expect(note.getByText('from $5 to $10')).toBeVisible();
	});
});

test.describe('Low colour', () => {
	test('grey frame and headers, the space’s colour on its marks; kept after a reload', async ({ page }) => {
		await start(page);
		await page.goto('/profile');
		await page.getByLabel('Low colour').check();
		await expect(page.locator('html')).toHaveAttribute('data-colour', 'low');
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Thesis ideas' }).click();
		const pane = page.getByRole('article', { name: 'Thesis ideas' });
		const backdrop = await page.evaluate(() => {
			const probe = document.createElement('div');
			probe.style.background = 'var(--backdrop)';
			document.body.append(probe);
			const c = getComputedStyle(probe).backgroundColor;
			probe.remove();
			return c;
		});
		await expect(pane).toHaveCSS('background-color', backdrop);
		await expect(pane.getByRole('button', { name: 'Edit', exact: true })).toHaveCSS('background-color', 'rgb(47, 95, 208)');
		await page.reload();
		await expect(page.locator('html')).toHaveAttribute('data-colour', 'low');
		await page.goto('/profile');
		await page.getByLabel('Low colour').uncheck();
		await expect(page.locator('html')).not.toHaveAttribute('data-colour', 'low');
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
		await other.getByPlaceholder(/Add a task/).fill('Written from tab two');
		await other.getByPlaceholder(/Add a task/).press('Enter');
		await expect(page.locator('[data-task]').filter({ hasText: 'Written from tab two' })).toBeVisible();
		// the first tab goes; the second becomes the leader and keeps working
		await page.close();
		await other.getByPlaceholder(/Add a task/).fill('After the leader left');
		await other.getByPlaceholder(/Add a task/).press('Enter');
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
