import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

/* A long note: it opens where it was left, its timeline moves through it, and what is typed stays as it was typed. */

const PARTS = 14;
const LINES = 30;
const LONG = Array.from({ length: PARTS }, (_, p) => `## Part ${p + 1}\n${Array.from({ length: LINES }, (_, l) => `Part ${p + 1}, line ${l + 1}: some words to read.`).join('\n\n')}`).join('\n\n');

async function longNote(page: Page, title = 'The long one', body = LONG) {
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByLabel('Title').fill(title);
	await add.getByLabel('Text').fill(body);
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: title })).toBeVisible();
}

const editorLine = (page: Page) => page.evaluate(() => {
	const s = getSelection()!;
	const at = s.anchorNode!.nodeType === 1 ? (s.anchorNode as HTMLElement) : s.anchorNode!.parentElement!;
	return at.closest('.cm-line')?.textContent ?? '';
});

test.describe('A long note', () => {
	test('opens where it was left, to read and to write', async ({ page }) => {
		await start(page);
		await longNote(page);
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').waitFor();
		// the cursor goes into the middle of the note, and writes there
		await page.keyboard.press('Control+End');
		for (let i = 0; i < 12; i++) await page.keyboard.press('PageUp');
		await page.keyboard.press('End');
		await page.keyboard.type(' Left here.');
		const line = await editorLine(page);
		expect(line).toContain('Left here.');
		await page.waitForTimeout(900);

		await page.reload();
		const left = page.locator('.preview').getByText('Left here.');
		await expect(left).toBeInViewport();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await expect(page.locator('.cm-line').filter({ hasText: 'Left here.' })).toBeInViewport();
		expect(await editorLine(page)).toBe(line);
		await page.keyboard.type(' And on.');
		await expect(page.locator('.cm-line').filter({ hasText: 'Left here. And on.' })).toHaveCount(1);

		// read elsewhere, Edit starts at what is being read
		await page.getByRole('button', { name: 'Done' }).click();
		await expect(page.locator('.preview').getByText('And on.')).toBeInViewport();
		await page.locator('.preview').evaluate((el) => (el.scrollTop = 0));
		await page.waitForTimeout(300);
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').waitFor();
		await expect.poll(() => editorLine(page)).toContain('Part 1');
	});

	test('a short note’s cursor is where it was', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Algorithms' }).click();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').waitFor();
		await page.locator('.cm-line').nth(1).click();
		await page.keyboard.press('End');
		const line = await editorLine(page);
		await page.waitForTimeout(700);
		await page.getByRole('button', { name: 'Done' }).click();
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Algorithms' }).click();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').waitFor();
		expect(await editorLine(page)).toBe(line);
		await page.keyboard.type('!');
		expect(await editorLine(page)).toBe(`${line}!`);
	});

	test('its timeline goes to a heading, reading and writing, and says which part is read', async ({ page }) => {
		await start(page);
		await longNote(page);
		const timeline = page.getByRole('navigation', { name: 'Timeline of the note' });
		await expect(timeline.getByRole('button')).toHaveCount(PARTS);
		await timeline.getByRole('button', { name: 'Part 9' }).click();
		await expect(page.locator('.preview').getByRole('heading', { name: 'Part 9' })).toBeInViewport();
		await expect(timeline.getByRole('button', { name: 'Part 9' })).toHaveAttribute('aria-current', 'location');
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').waitFor();
		await timeline.getByRole('button', { name: 'Part 3' }).click();
		await expect(page.locator('.cm-line').filter({ hasText: /^## Part 3$/ })).toBeInViewport();
		expect(await editorLine(page)).toBe('## Part 3');
		// a short note has none
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await expect(page.locator('.pane h1')).toBeVisible();
		await page.waitForTimeout(400);
		await expect(timeline).toHaveCount(0);
	});

	test('a deleted note leaves no place behind', async ({ page }) => {
		await start(page);
		await longNote(page);
		await page.locator('.preview').evaluate((el) => (el.scrollTop = 3000));
		await expect.poll(() => page.evaluate(() => localStorage.getItem('pallino.notePlaces') ?? '{}')).not.toBe('{}');
		await page.getByRole('button', { name: 'More' }).click();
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
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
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
