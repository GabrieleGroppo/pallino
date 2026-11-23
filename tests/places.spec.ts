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

	test('its title goes with the text, reading and writing, and comes back at the top', async ({ page }) => {
		await start(page);
		await longNote(page);
		const title = page.locator('.pane h1');
		const preview = page.locator('.preview');
		await expect(title).toBeInViewport();
		// the text starts under it
		const first = preview.getByRole('heading', { name: 'Part 1', exact: true });
		expect((await first.boundingBox())!.y).toBeGreaterThan((await title.boundingBox())!.y + 30);
		await preview.evaluate((el) => (el.scrollTop = 1500));
		await expect(title).not.toBeInViewport();
		await preview.evaluate((el) => (el.scrollTop = 0));
		await expect(title).toBeInViewport();
		// one point of the timeline puts its heading at the top, not under the title
		await page.getByRole('navigation', { name: 'Timeline of the note' }).getByRole('button', { name: 'Part 9' }).click();
		await expect(title).not.toBeInViewport();
		const top = async () => (await preview.getByRole('heading', { name: 'Part 9', exact: true }).boundingBox())!.y - (await preview.boundingBox())!.y;
		await expect.poll(async () => Math.abs(await top())).toBeLessThan(60);

		await preview.evaluate((el) => (el.scrollTop = 0));
		await page.waitForTimeout(300);
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		await page.locator('.cm-content').waitFor();
		const field = page.getByLabel('Title');
		await expect(field).toBeInViewport();
		const write = page.locator('.write');
		await write.evaluate((el) => (el.scrollTop = 1500));
		await expect(field).not.toBeInViewport();
		// only the lines in view are drawn, however long the note
		expect(await page.locator('.cm-line').count()).toBeLessThan(200);
		// what is written at the end stays in sight
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type(' The very end.');
		await expect(page.locator('.cm-line').filter({ hasText: 'The very end.' })).toBeInViewport();
		await write.evaluate((el) => (el.scrollTop = 0));
		await expect(field).toBeInViewport();
		await field.fill('Another name');
		await page.getByRole('button', { name: 'Done' }).click();
		await expect(page.locator('.pane h1')).toHaveText('Another name');
	});

	test('its text goes to the bottom, under what floats there, and its end comes up over it', async ({ page }) => {
		await start(page);
		await longNote(page);
		const pane = (await page.locator('.pane').boundingBox())!;
		const bottom = async (what: string) => {
			const box = (await page.locator(what).boundingBox())!;
			return box.y + box.height;
		};
		expect(Math.abs((await bottom('.preview')) - (pane.y + pane.height))).toBeLessThan(2);
		const edit = page.getByRole('button', { name: 'Edit', exact: true });
		await page.locator('.preview').evaluate((el) => (el.scrollTop = el.scrollHeight));
		const last = page.locator('.preview').getByText(`Part ${PARTS}, line ${LINES}: some words to read.`);
		await expect(last).toBeInViewport();
		await expect.poll(async () => (await last.boundingBox())!.y + (await last.boundingBox())!.height < (await edit.boundingBox())!.y).toBe(true);

		await edit.click();
		await page.locator('.cm-content').waitFor();
		expect(Math.abs((await bottom('.write')) - (pane.y + pane.height))).toBeLessThan(2);
		// a line written at the bottom isn't under the bar
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+Home');
		for (let i = 0; i < 40; i++) await page.keyboard.press('ArrowDown');
		const bar = (await page.getByRole('toolbar', { name: 'Formatting' }).boundingBox())!;
		const cursor = (await page.locator('.cm-cursor').first().boundingBox())!;
		expect(cursor.y + cursor.height).toBeLessThanOrEqual(bar.y);
		// and the bar is in the middle, with Done at the end
		expect(Math.abs(bar.x + bar.width / 2 - (pane.x + pane.width / 2))).toBeLessThan(4);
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
