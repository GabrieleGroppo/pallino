import { expect, test, type Page } from '@playwright/test';
import { lockNote, start, unlockNote } from './helpers';

/* A long note: it opens where it was left, its timeline moves through it, and what is typed stays as it was typed. */

const PARTS = 14;
const LINES = 30;
const LONG = Array.from({ length: PARTS }, (_, p) => `## Part ${p + 1}\n${Array.from({ length: LINES }, (_, l) => `Part ${p + 1}, line ${l + 1}: some words to read.`).join('\n\n')}`).join('\n\n');

async function longNote(page: Page, title = 'The long one', body = LONG) {
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	// a note is its text: its first heading leads, and names it
	await add.getByRole('textbox', { name: 'Note text' }).fill(`# ${title}\n\n${body}`);
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: title })).toBeVisible();
	await expect(page.locator('.cm-content')).toBeVisible();
}

const editorLine = (page: Page) => page.evaluate(() => {
	const s = getSelection()!;
	const at = s.anchorNode!.nodeType === 1 ? (s.anchorNode as HTMLElement) : s.anchorNode!.parentElement!;
	return at.closest('.cm-line')?.textContent ?? '';
});

test.describe('A long note', () => {
	test('opens where it was left, to read and to write (the phone’s 0.19)', async ({ page }) => {
		await start(page);
		await longNote(page);
		await page.locator('.cm-content').click();
		// the cursor goes into the middle of the note, and writes there
		await page.keyboard.press('Control+End');
		for (let i = 0; i < 12; i++) await page.keyboard.press('PageUp');
		await page.keyboard.press('End');
		await page.keyboard.type(' Left here.');
		const line = await editorLine(page);
		expect(line).toContain('Left here.');
		await page.waitForTimeout(900);

		// opened again, written, it is there: E puts the cursor back where it was
		await page.reload();
		await expect(page.locator('.cm-line').filter({ hasText: 'Left here.' })).toBeInViewport();
		await page.keyboard.press('e');
		await expect(page.locator('.cm-content')).toBeFocused();
		expect(await editorLine(page)).toBe(line);
		await page.keyboard.type(' And on.');
		await expect(page.locator('.cm-line').filter({ hasText: 'Left here. And on.' })).toHaveCount(1);

		// locked, it is read from there; read elsewhere, unlocking starts at what is being read
		await lockNote(page);
		await expect(page.locator('.preview').getByText('And on.')).toBeInViewport();
		await page.waitForTimeout(600);
		await page.reload();
		await expect(page.locator('.preview').getByText('And on.')).toBeInViewport();
		await page.locator('.preview').evaluate((el) => (el.scrollTop = 0));
		await page.waitForTimeout(300);
		await page.getByRole('button', { name: 'Unlock to write' }).click();
		await expect(page.locator('.cm-content')).toBeFocused();
		await expect.poll(() => editorLine(page)).toContain('The long one');
	});

	test('a short note’s cursor is where it was', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label^="Algorithms"]').click();
		await page.locator('.cm-content').waitFor();
		await page.locator('.cm-line').nth(1).click();
		await page.keyboard.press('End');
		const line = await editorLine(page);
		await page.waitForTimeout(700);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label^="Algorithms"]').click();
		await page.locator('.cm-content').waitFor();
		await page.keyboard.press('e');
		expect(await editorLine(page)).toBe(line);
		await page.keyboard.type('!');
		expect(await editorLine(page)).toBe(`${line}!`);
	});

	test('its timeline goes to a heading, reading and writing, and says which part is read', async ({ page }) => {
		await start(page);
		await longNote(page);
		const timeline = page.getByRole('navigation', { name: 'Timeline of the note' });
		await expect(timeline.getByRole('button')).toHaveCount(PARTS + 1);
		await timeline.getByRole('button', { name: 'Part 3' }).click();
		await expect(page.locator('.cm-line').filter({ hasText: /^## Part 3$/ })).toBeInViewport();
		expect(await editorLine(page)).toBe('## Part 3');
		await lockNote(page);
		await timeline.getByRole('button', { name: 'Part 9' }).click();
		await expect(page.locator('.preview').getByRole('heading', { name: 'Part 9' })).toBeInViewport();
		await expect(timeline.getByRole('button', { name: 'Part 9' })).toHaveAttribute('aria-current', 'location');
		// a short note has none
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await expect(page.getByRole('article', { name: 'Passport renewal' })).toBeVisible();
		await page.waitForTimeout(400);
		await expect(timeline).toHaveCount(0);
	});

	test('no title over its text: its first heading leads, its name is in Rename', async ({ page }) => {
		await start(page);
		await longNote(page);
		await expect(page.locator('.pane h1')).toHaveCount(0);
		await expect(page.getByLabel('Title')).toHaveCount(0);
		const lead = page.locator('.cm-line.cm-live-h1').filter({ hasText: 'The long one' });
		await expect(lead).toBeInViewport();
		const write = page.locator('.write');
		await write.evaluate((el) => (el.scrollTop = 1500));
		await expect(lead).not.toBeInViewport();
		// only the lines in view are drawn, however long the note
		expect(await page.locator('.cm-line').count()).toBeLessThan(200);
		// what is written at the end stays in sight
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type(' The very end.');
		await expect(page.locator('.cm-line').filter({ hasText: 'The very end.' })).toBeInViewport();
		// one point of the timeline puts its heading at the top
		await lockNote(page);
		const preview = page.locator('.preview');
		await page.getByRole('navigation', { name: 'Timeline of the note' }).getByRole('button', { name: 'Part 9' }).click();
		const top = async () => (await preview.getByRole('heading', { name: 'Part 9', exact: true }).boundingBox())!.y - (await preview.boundingBox())!.y;
		await expect.poll(async () => Math.abs(await top())).toBeLessThan(60);
		// its name: it followed the text, and another one is given in Rename
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Rename' }).click();
		const rename = page.getByRole('dialog', { name: 'Rename note' });
		await expect(rename.getByLabel('Name')).toHaveValue('');
		await expect(rename).toContainText('“The long one”');
		await rename.getByLabel('Name').fill('Another name');
		await rename.getByRole('button', { name: 'Save' }).click();
		await expect(page.getByRole('article', { name: 'Another name' })).toBeVisible();
		// the text is as it was, its heading first: the preview has scrolled past it (and draws only what is in sight),
		// the timeline of the note has it
		await expect(page.getByRole('navigation', { name: 'Timeline of the note' }).getByRole('button').first()).toHaveText('The long one');
	});

	test('its text goes to the bottom, under what floats there, and its end comes up over it', async ({ page }) => {
		await start(page);
		await longNote(page);
		const pane = (await page.locator('.pane').boundingBox())!;
		const bottom = async (what: string) => {
			const box = (await page.locator(what).boundingBox())!;
			return box.y + box.height;
		};
		expect(Math.abs((await bottom('.write')) - (pane.y + pane.height))).toBeLessThan(2);
		// a line written at the bottom isn't under the bar
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+Home');
		for (let i = 0; i < 40; i++) await page.keyboard.press('ArrowDown');
		const bar = (await page.getByRole('toolbar', { name: 'Formatting' }).boundingBox())!;
		const cursor = (await page.locator('.cm-cursor').first().boundingBox())!;
		expect(cursor.y + cursor.height).toBeLessThanOrEqual(bar.y);
		// and the bar is in the middle of the window, as the text is, not of the pane beside the sidebar
		const middle = await page.evaluate(() => innerWidth / 2);
		expect(Math.abs(bar.x + bar.width / 2 - middle)).toBeLessThan(4);
		// locked, the preview goes to the bottom too, its end in sight
		await lockNote(page);
		expect(Math.abs((await bottom('.preview')) - (pane.y + pane.height))).toBeLessThan(2);
		await page.locator('.preview').evaluate((el) => (el.scrollTop = el.scrollHeight));
		await expect(page.locator('.preview').getByText(`Part ${PARTS}, line ${LINES}: some words to read.`)).toBeInViewport();
	});

	test('a deleted note leaves no place behind', async ({ page }) => {
		await start(page);
		await longNote(page);
		await page.locator('.write').evaluate((el) => (el.scrollTop = 3000));
		await expect.poll(() => page.evaluate(() => localStorage.getItem('pallino.notePlaces') ?? '{}')).not.toBe('{}');
		await page.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: 'Delete' }).click();
		await page.getByRole('dialog', { name: /^Delete/ }).getByRole('button', { name: 'Delete' }).click();
		await expect(page.getByText('Deleted “The long one”')).toBeVisible();
		expect(await page.evaluate(() => localStorage.getItem('pallino.notePlaces'))).toBe('{}');
	});
});

test.describe('What is typed', () => {
	test('stays as it was typed while it is saved, with one cursor', async ({ page, browserName }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await unlockNote(page);
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		if (browserName === 'chromium') await (await page.context().newCDPSession(page)).send('Emulation.setCPUThrottlingRate', { rate: 6 });
		// every text the editor has had, from here on: after the last key, only one
		await page.keyboard.type(' typed in two');
		await page.waitForTimeout(250);
		await page.keyboard.type(' goes');
		await page.evaluate(() => {
			const w = window as Window & { texts?: Set<string> };
			w.texts = new Set();
			const read = () => w.texts!.add(document.querySelector('.cm-content')?.textContent ?? '');
			read();
			new MutationObserver(read).observe(document.querySelector('.cm-content')!, { childList: true, subtree: true, characterData: true });
		});
		await page.waitForTimeout(2500);
		const texts = await page.evaluate(() => [...(window as Window & { texts?: Set<string> }).texts!]);
		expect(texts).toHaveLength(1);
		expect(texts[0]).toMatch(/passport\. typed in two goes$/);
		await expect(page.locator('.cm-cursor')).toHaveCount(1);
	});
});
