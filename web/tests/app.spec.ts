import { expect, test, type Page } from '@playwright/test';
import { addTasks, lockNote, noteRow, noteText, openAdd, openNewNote, openSpace, setNote, start, TODAY, unlockNote } from './helpers';

const row = (page: Page, title: string) => page.locator('[data-task]').filter({ has: page.locator('.title').getByText(title, { exact: true }) });
const side = (page: Page) => page.getByRole('complementary', { name: 'Task' });
const sidebar = (page: Page) => page.getByRole('navigation', { name: 'Main' });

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
	test('with nothing to do there is a picture, and no task suggested', async ({ page }) => {
		await start(page, false);
		const picture = page.getByRole('img', { name: 'Nothing to do' });
		await expect(picture).toBeVisible();
		await expect(page.getByText('Buy milk')).toHaveCount(0);
		await addTasks(page, 'Buy bread');
		await expect(row(page, 'Buy bread')).toBeVisible();
		await expect(picture).toHaveCount(0);
		// all done: the picture again, over what is done
		await page.getByRole('button', { name: 'Complete “Buy bread”' }).click();
		await expect(picture).toBeVisible();
		await expect(page.getByRole('listbox', { name: 'Tasks' }).getByRole('button', { name: 'Done', exact: true })).toBeVisible();
	});

	test('shows the demo day by day, and by project, priority or person', async ({ page }) => {
		await start(page);
		await expect(page.getByRole('heading', { name: 'tasks', level: 1 })).toBeVisible();
		await expect(page.getByText('4 today', { exact: true })).toBeVisible();
		const list = page.getByRole('listbox', { name: 'Tasks' });
		await expect(list.getByRole('heading').first()).toContainText(/Today\s*Wed 4 Nov/);
		await expect(list.getByRole('heading', { name: /Tomorrow\s*Thu 5 Nov/ })).toBeVisible();
		const by = page.getByRole('group', { name: 'Grouped by' });
		await by.getByRole('button', { name: 'Project' }).click();
		await expect(list.getByRole('heading', { name: /#Exams/ })).toBeVisible();
		await by.getByRole('button', { name: 'Priority' }).click();
		await expect(list.getByRole('heading').first()).toContainText('!!! Urgent');
		await by.getByRole('button', { name: 'Person' }).click();
		await expect(list.getByRole('heading', { name: /Luca/ })).toBeVisible();
		// kept as it was left
		await page.reload();
		await expect(by.getByRole('button', { name: 'Person' })).toHaveAttribute('aria-pressed', 'true');
	});

	test('completes a task, and Undo puts it back', async ({ page }) => {
		await start(page);
		await page.getByRole('button', { name: 'Complete “Call the dentist”' }).click();
		await expect(row(page, 'Call the dentist')).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(row(page, 'Call the dentist')).toBeVisible();
	});

	test('a task opens beside the list, and its line is all of it', async ({ page }) => {
		await start(page);
		await row(page, 'Call the dentist').click();
		const line = side(page).getByRole('textbox', { name: 'The task, in one line' });
		await expect(line).toHaveValue('Call the dentist today 17:30 !');
		// the list stays there, and another task takes its place
		await row(page, 'Submit Machine Learning assignment').click();
		await expect(line).toHaveValue('Submit Machine Learning assignment today 21:00 !!! #Exams by friday 23:59');
		await line.fill('Submit the assignment tomorrow 9:00 !! #Thesis @Marta');
		await line.press('Enter');
		await expect(row(page, 'Submit the assignment')).toContainText('#Thesis');
		await expect(row(page, 'Submit the assignment')).toContainText('9:00');
		await expect(side(page).getByRole('button', { name: 'Tomorrow' })).toHaveAttribute('aria-pressed', 'true');
		await expect(side(page).getByRole('button', { name: '!! High' })).toHaveAttribute('aria-pressed', 'true');
		await page.keyboard.press('Escape');
		await page.keyboard.press('Escape');
		await expect(side(page)).toHaveCount(0);
	});

	test('its choices and its details are kept after a reload', async ({ page }) => {
		await start(page);
		await row(page, 'Call the dentist').click();
		await side(page).getByRole('button', { name: '!!! Urgent' }).click();
		await side(page).getByRole('button', { name: 'Monday' }).click();
		await side(page).getByRole('button', { name: 'Details' }).click();
		const desc = side(page).getByRole('textbox', { name: 'Description' });
		await desc.fill('The one in via Roma');
		await desc.blur();
		await side(page).getByLabel('Duration').selectOption({ label: '30 min' });
		// each on what the one before left, quick as they are
		await expect(side(page).getByRole('textbox', { name: 'The task, in one line' })).toHaveValue('Call the dentist monday 17:30 ~30m !!!');
		await page.goto(`/tasks?today=${TODAY}&task=${new URL(page.url()).searchParams.get('task')}`);
		await expect(side(page).getByRole('button', { name: '!!! Urgent' })).toHaveAttribute('aria-pressed', 'true');
		await expect(side(page).getByRole('button', { name: 'Monday' })).toHaveAttribute('aria-pressed', 'true');
		await expect(side(page)).toContainText('The one in via Roma');
	});

	test('a space, then a project of it: each is its page, and Filters narrows it', async ({ page }) => {
		await start(page);
		await sidebar(page).getByRole('link', { name: /^University/ }).click();
		await expect(page.getByRole('heading', { name: 'University', level: 1 })).toBeVisible();
		await expect(row(page, 'Call the dentist')).toHaveCount(0);
		await expect(row(page, 'Submit Machine Learning assignment')).toBeVisible();
		await sidebar(page).getByRole('link', { name: /^#Exams/ }).click();
		await expect(page.getByRole('heading', { name: '#Exams', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Filters: off' }).click();
		const filters = page.getByRole('dialog', { name: 'Filters' });
		await filters.getByRole('radio', { name: 'Today' }).click();
		await filters.getByRole('button', { name: /^Show \d+ tasks?$/ }).click();
		await expect(page.getByRole('button', { name: 'Filters: on' })).toBeVisible();
		// what is done is there too, folded
		await expect(page.getByRole('listbox', { name: 'Tasks' }).getByRole('heading')).toHaveText([/^Today/, /^Done/]);
	});

	test('X completes the selected task and the next one is selected; Delete takes it to the trash', async ({ page }) => {
		await start(page);
		await page.keyboard.press('j');
		const selected = page.locator('[data-task][aria-selected="true"]');
		const title = async () => (await selected.locator('.title').innerText()).trim();
		await expect(selected).toHaveCount(1);
		const first = await title();
		await page.keyboard.press('x');
		await expect(row(page, first)).toHaveCount(0);
		await expect(selected).toHaveCount(1);
		// one with subtasks asks about them first
		const second = await title();
		await page.keyboard.press('Delete');
		await page.getByRole('dialog', { name: 'Delete its subtasks too?' }).getByRole('button', { name: 'Delete all' }).click();
		await expect(row(page, second)).toHaveCount(0);
		await expect(selected).toHaveCount(1);
		await page.goto('/trash');
		await expect(page.getByRole('main')).toContainText(second);
	});

	test('the tasks added one after the other are all there after a reload, the last one first', async ({ page }) => {
		await start(page, false);
		const add = await openAdd(page);
		const field = add.getByRole('textbox', { name: 'Task' });
		await expect(field).toBeFocused();
		// as fast as one writes: Enter doesn't wait for the one before to be saved
		const all = Array.from({ length: 8 }, (_, i) => `Errand ${i + 1}`);
		await page.keyboard.type(all.map((t) => `${t}\n`).join(''));
		await expect(field).toHaveValue('');
		await page.keyboard.press('Escape');
		await expect(page.locator('[data-task]')).toHaveCount(all.length);
		await page.reload();
		await expect(page.locator('[data-task] .title')).toHaveText(all.reverse());
	});
});

test.describe('Notes', () => {
	test('lists them by when they were written, each with its space and projects', async ({ page }) => {
		await start(page);
		await sidebar(page).getByRole('link', { name: 'Notes', exact: true }).click();
		await expect(page.getByRole('heading', { name: 'notes', level: 1 })).toBeVisible();
		await expect(page.getByText('7 notes', { exact: true })).toBeVisible();
		await expect(page.locator('[data-note]')).toHaveCount(7);
		await expect(noteRow(page, 'Passport renewal')).toContainText('#Paperwork');
		await page.getByRole('group', { name: 'Notes' }).getByRole('link', { name: '#Paperwork' }).click();
		await expect(page.getByRole('heading', { name: '#Paperwork', level: 1 })).toBeVisible();
		await expect(noteRow(page, 'Passport renewal')).toBeVisible();
		await expect(noteRow(page, 'Thesis ideas')).toHaveCount(0);
	});

	test('a note is written on its page, saved by itself, and its first line names it', async ({ page }) => {
		await openNewNote(page, 'Words');
		await setNote(page, '# Passport and visa\nTwo photos¦');
		await page.keyboard.type(', **bold** too.');
		await expect(page.getByRole('article', { name: 'Passport and visa' })).toBeVisible();
		await page.waitForTimeout(900);
		await page.reload();
		await expect(page.locator('.cm-content')).toContainText('Two photos');
		expect(await noteText(page)).toBe('# Passport and visa\nTwo photos, **bold** too.');
		await page.goto('/notes');
		await expect(noteRow(page, 'Passport and visa')).toBeVisible();
	});

	test('locked, it is only read, its to-dos still ticked, and it opens as it was left', async ({ page }) => {
		await openNewNote(page, 'Words');
		await setNote(page, 'Packing\n- [ ] tent\n- [x] stove');
		await lockNote(page);
		await page.locator('.cm-content').click();
		await page.keyboard.type('zzz');
		expect(await noteText(page)).toBe('Packing\n- [ ] tent\n- [x] stove');
		await page.locator('.cm-content').getByRole('checkbox').first().click();
		await expect.poll(() => noteText(page)).toBe('Packing\n- [x] tent\n- [x] stove');
		await page.waitForTimeout(900);
		await page.reload();
		await expect(page.getByRole('button', { name: 'Locked', exact: true })).toHaveAttribute('aria-pressed', 'true');
		expect(await noteText(page)).toBe('Packing\n- [x] tent\n- [x] stove');
	});

	test('a "-" under a line leaves it a line, not a heading (no Setext)', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await noteRow(page, 'Passport renewal').click();
		await unlockNote(page);
		await setNote(page, 'Title\n\nWords\n-¦');
		const words = page.locator('.cm-line').filter({ hasText: /^Words$/ });
		// a heading would be drawn in a span of its own, larger
		await expect(words.locator('span')).toHaveCount(0);
		await page.keyboard.type('--');
		await expect(words.locator('span')).toHaveCount(0);
	});

	test('formulas, callouts, diagrams, tables and footnotes are the words they are written with, and stay so', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await noteRow(page, 'Passport renewal').click();
		await unlockNote(page);
		const text = 'Old marks\n\n> [!TIP]- Bring water\n> a bottle\n\nThe price is $5, the area $x^2$ and ==this== H~2~O[^1].\n\n$$\n\\int_0^1 x\n$$\n\n```mermaid\ngraph TD; A-->B\n```\n\n| a | b |\n|---|--:|\n| 1 | 2 |\n\n[^1]: the source  \n\n<details>html</details>\n';
		await setNote(page, text + '¦');
		await page.keyboard.type('end');
		const said = page.locator('.cm-content');
		await expect(said).toContainText('[!TIP]- Bring water');
		await expect(said).toContainText('$x^2$');
		await expect(said).toContainText('==this==');
		await expect(said).toContainText('[^1]: the source');
		await expect(page.locator('.katex, .mermaid, [data-callout]')).toHaveCount(0);
		await page.waitForTimeout(900);
		await page.reload();
		await expect(said).toContainText('Old marks');
		expect(await noteText(page)).toBe(text + 'end');
	});

	test('a pair in an old link opens the first note alone', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await expect(page.locator('[data-note]')).toHaveCount(7);
		const ids = await page.locator('[data-note]').evaluateAll((all) => all.slice(0, 2).map((el) => (el as HTMLElement).dataset.note!));
		await page.goto(`/note/${ids[0]}?with=${ids[1]}`);
		await expect(page.locator('.note-page')).toHaveCount(1);
	});

	test('⋯ deletes a note, with Undo; there is no archive and no template, and their old pages lead to the notes', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		const more = async (what: string) => {
			await page.getByRole('button', { name: 'More', exact: true }).click();
			await page.getByRole('menuitem', { name: what }).click();
		};
		await noteRow(page, 'Passport renewal').click();
		await more('Delete');
		await expect(page.getByText('Note deleted')).toBeVisible();
		await expect(noteRow(page, 'Passport renewal')).toHaveCount(0);
		await page.getByRole('button', { name: 'Undo' }).click();
		await noteRow(page, 'Passport renewal').click();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await expect(page.getByRole('menuitem', { name: 'Delete' })).toBeVisible();
		await expect(page.getByRole('menuitem', { name: /archive|template/i })).toHaveCount(0);
		await page.goto('/profile');
		await expect(page.getByRole('main').getByRole('link', { name: /trash/i })).toBeVisible();
		await expect(page.getByRole('main').getByRole('link', { name: /archive|template/i })).toHaveCount(0);
		for (const old of ['/archive', '/templates']) {
			await page.goto(old);
			await expect(page).toHaveURL(/\/notes$/);
			await expect(noteRow(page, 'Passport renewal')).toBeVisible();
		}
	});

	test('is printed as a page of its own, whole, from ⋯ and with Ctrl P', async ({ page, context }) => {
		// the print dialog can't be driven: the page given to it is kept instead
		await context.addInitScript(() => {
			if (window.parent === window) return;
			window.print = () => {
				const top = window.parent as Window & { printed?: { title: string; text: string; bold: number } };
				top.printed = {
					title: document.title,
					text: (document.body.textContent ?? '').replace(/\s+/g, ' '),
					bold: document.querySelectorAll('strong, b').length
				};
				setTimeout(() => window.dispatchEvent(new Event('afterprint')), 0);
			};
		});
		type Printed = Window & { printed?: { title: string; text: string; bold: number } };
		const printed = () => page.evaluate(() => (window as Printed).printed);
		await openNewNote(page, 'Words');
		await setNote(page, '# Printable\nText with $x^2$ and **bold**\n\n> quoted\n');
		await expect(page.getByRole('article', { name: 'Printable' })).toBeVisible();
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: /Print or PDF/ }).click();
		await expect.poll(printed).toMatchObject({ title: 'Printable', bold: 1 });
		expect((await printed())!.text).toContain('$x^2$');
		expect((await printed())!.text).toContain('quoted');
		// the frame goes, and the tab has its title back
		await expect(page.locator('iframe')).toHaveCount(0);
		await page.evaluate(() => delete (window as Printed).printed);
		await page.keyboard.press('Control+p');
		await expect.poll(printed).toMatchObject({ title: 'Printable' });
	});
});

test.describe('Spaces', () => {
	test('are renamed, coloured and filled where they are written', async ({ page }) => {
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
		// a project with a name there already is refused, and keeps its own
		await card.getByLabel('Project name').nth(1).fill('Paperwork');
		await page.keyboard.press('Enter');
		await expect(page.getByText('This space has a project with that name')).toBeVisible();
		await expect(card.getByLabel('Project name').nth(1)).toHaveValue('Garden');
		await page.reload();
		await expect(card.getByRole('radio', { name: 'Teal' })).toBeChecked();
	});

	test('are put in the order wanted, with the arrows or dragged, as the sidebar has them', async ({ page }) => {
		await start(page);
		await page.keyboard.press('s');
		await expect(page.getByRole('heading', { name: 'spaces', level: 1 })).toBeVisible();
		const list = page.getByRole('main').getByRole('list').last();
		const names = list.locator('strong');
		await expect(names).toHaveText(['University', 'Personal', 'Rotaract']);
		// ↑ and ↓ on the handle move it a step, the handle keeping the focus
		const handle = list.getByRole('button', { name: 'Move Personal' });
		await handle.focus();
		await page.keyboard.press('ArrowUp');
		await expect(names).toHaveText(['Personal', 'University', 'Rotaract']);
		await expect(handle).toBeFocused();
		// dragged past half of the row under it, a space takes its place
		const from = (await list.getByRole('button', { name: 'Move University' }).boundingBox())!;
		const rot = (await list.getByRole('link', { name: /^Rotaract/ }).boundingBox())!;
		await page.mouse.move(from.x + from.width / 2, from.y + from.height / 2);
		await page.mouse.down();
		await page.mouse.move(from.x + from.width / 2, rot.y + rot.height * 0.6, { steps: 8 });
		await page.mouse.up();
		await expect(names).toHaveText(['Personal', 'Rotaract', 'University']);
		// the list has the new order at once, the sidebar once it is saved: only then is the page loaded again
		await expect(sidebar(page).getByRole('link', { name: /^(Personal|Rotaract|University)/ })).toHaveText([/Personal/, /Rotaract/, /University/]);
		await page.reload();
		await expect(names).toHaveText(['Personal', 'Rotaract', 'University']);
		await expect(sidebar(page).getByRole('link', { name: /^(Personal|Rotaract|University)/ })).toHaveText([/Personal/, /Rotaract/, /University/]);
	});

	test('a new one opens to be filled', async ({ page }) => {
		await start(page);
		await page.goto('/spaces');
		await page.getByRole('main').getByRole('button', { name: 'New space' }).click();
		const dialog = page.getByRole('dialog', { name: 'New space' });
		await dialog.getByLabel('Name').fill('Home');
		await dialog.getByRole('button', { name: 'Create' }).click();
		await expect(sidebar(page).getByRole('link', { name: /^Home/ })).toBeVisible();
	});

	test('a project has the icon its name suggests, or another, and Undo gives a deleted one back to its tasks', async ({ page }) => {
		await start(page);
		const uni = await openSpace(page, 'University');
		await uni.getByRole('button', { name: 'Icon of Thesis' }).click();
		const grid = uni.getByRole('radiogroup', { name: 'Icon of Thesis' });
		await expect(grid.getByRole('radio', { name: 'No icon' })).toHaveAttribute('aria-checked', 'true');
		await grid.getByRole('radio', { name: 'rocket' }).click();
		await expect(grid).toHaveCount(0);
		const add = uni.getByRole('textbox', { name: 'Add a project' });
		await add.fill('Viaggio a Lisbona');
		await add.press('Enter');
		await uni.getByRole('button', { name: 'Icon of Viaggio a Lisbona' }).click();
		await expect(uni.getByRole('radio', { name: 'travel' })).toHaveAttribute('aria-checked', 'true');
		await page.keyboard.press('Escape');
		await uni.getByRole('button', { name: 'Delete Thesis' }).click();
		await expect(uni.getByLabel('Project name')).toHaveCount(2);
		await page.getByRole('button', { name: 'Undo' }).click();
		await expect(uni.getByLabel('Project name')).toHaveCount(3);
		await page.goto(`/tasks?today=${TODAY}`);
		await sidebar(page).getByRole('link', { name: /^University/ }).click();
		await sidebar(page).getByRole('link', { name: /^#Thesis/ }).click();
		await expect(page.locator('[data-task]').first()).toBeVisible();
	});
});

test.describe('Themes', () => {
	test('are the ones there are, and the one chosen is kept after a reload', async ({ page }) => {
		await start(page);
		const html = page.locator('html');
		await expect(html).toHaveAttribute('data-app-theme', 'pallino');
		await page.goto('/profile');
		const themes = page.getByRole('radiogroup', { name: 'Theme' });
		await expect(themes.getByRole('radio', { name: 'Pallino' })).toHaveAttribute('aria-checked', 'true');
		// Material You is the phone's wallpaper's: not offered on a computer
		await expect(themes.getByRole('radio')).toHaveText(['Pallino', 'Typewriter', 'Dracula']);
		await themes.getByRole('radio', { name: 'Dracula' }).click();
		await expect(html).toHaveAttribute('data-app-theme', 'dracula');
		await page.reload();
		await expect(html).toHaveAttribute('data-app-theme', 'dracula');
	});

	test('one no longer there is Pallino’s', async ({ page }) => {
		// as Fireworks left it in this browser
		await page.addInitScript(() => localStorage.setItem('pallino.look', JSON.stringify({ appTheme: 'fireworks', noteFont: 'theme' })));
		await start(page);
		await expect(page.locator('html')).toHaveAttribute('data-app-theme', 'pallino');
	});

	test('one has its typefaces, and notes the one chosen', async ({ page }) => {
		await start(page);
		await page.goto('/profile');
		await page.getByRole('radiogroup', { name: 'Theme' }).getByRole('radio', { name: 'Typewriter' }).click();
		await expect(page.locator('body')).toHaveCSS('font-family', /iA Writer Quattro/);
		await page.getByRole('radiogroup', { name: 'Note font' }).getByRole('radio', { name: 'Literata' }).click();
		await expect(page.locator('html')).toHaveAttribute('data-note-font', 'literata');
		await page.goto('/notes');
		await noteRow(page, 'Thesis ideas').click();
		await expect(page.locator('.cm-scroller').first()).toHaveCSS('font-family', /Literata Variable/);
		// kept for the first paint of the next visit, before the settings are read
		await page.reload();
		await expect(page.locator('html')).toHaveAttribute('data-app-theme', 'typewriter');
	});
});

test.describe('Everywhere', () => {
	test('a second tab uses the first one’s database', async ({ page, context }) => {
		await start(page);
		const other = await context.newPage();
		await other.goto(`/tasks?today=${TODAY}`);
		await expect(row(other, 'Call the dentist')).toBeVisible();
		await addTasks(other, 'Written from tab two');
		await expect(row(page, 'Written from tab two')).toBeVisible();
		// the first tab goes; the second becomes the leader and keeps working
		await page.close();
		await addTasks(other, 'After the leader left');
		await expect(row(other, 'After the leader left')).toBeVisible();
	});

	test('opens offline from the cache', async ({ page, context, browserName }) => {
		test.skip(browserName !== 'chromium', 'context.setOffline with a service worker is reliable in Chromium');
		await start(page);
		await page.waitForFunction(() => navigator.serviceWorker?.ready.then(() => true), null, { timeout: 15_000 });
		await page.reload();
		await page.waitForFunction(() => navigator.serviceWorker.controller != null, null, { timeout: 15_000 });
		await context.setOffline(true);
		await page.reload();
		await expect(row(page, 'Call the dentist')).toBeVisible();
		await context.setOffline(false);
	});
});
