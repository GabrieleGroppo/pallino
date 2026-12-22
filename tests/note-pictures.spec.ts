import { readFileSync } from 'node:fs';
import { strFromU8, unzipSync } from 'fflate';
import { expect, test, type Page } from '@playwright/test';
import { lockNote, noteText, openNewNote, setNote } from './helpers';

/* The captions of a note's pictures, their place under the items of a list, and the files they are saved in. */

/** Pastes in the note a picture [w] × [h] of one [colour], as a program that copies pictures gives it. */
async function pastePicture(page: Page, colour = '#c03', w = 300, h = 120) {
	const before = await page.locator('.cm-live-picture').count();
	await page.locator('.cm-content').evaluate(
		async (el, [colour, w, h]) => {
			const canvas = new OffscreenCanvas(w as number, h as number);
			const ctx = canvas.getContext('2d')!;
			ctx.fillStyle = colour as string;
			ctx.fillRect(0, 0, w as number, h as number);
			const clipboardData = new DataTransfer();
			clipboardData.items.add(new File([await canvas.convertToBlob({ type: 'image/png' })], 'p.png', { type: 'image/png' }));
			el.dispatchEvent(new ClipboardEvent('paste', { clipboardData, bubbles: true, cancelable: true }));
		},
		[colour, w, h] as const
	);
	await expect(page.locator('.cm-live-picture img')).toHaveCount(before + 1);
}

const pictures = (page: Page) => page.locator('.cm-live-picture');

async function saveAs(page: Page, what: 'Save as Markdown' | 'Save as .pallino') {
	await page.getByRole('button', { name: 'More', exact: true }).click();
	const down = page.waitForEvent('download');
	await page.getByRole('menuitem', { name: what }).click();
	const file = await down;
	return { name: file.suggestedFilename(), bytes: readFileSync(await file.path()) };
}

test.describe('The caption of a picture', () => {
	test('is written on the page, and is the words of its Markdown', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Above\n');
		await pastePicture(page);
		expect((await noteText(page)).trimEnd()).toBe('Above\n\n![](img/#a.webp)');
		await pictures(page).locator('img').click();
		await pictures(page).getByRole('button', { name: 'Add a caption' }).click();
		await expect(page.getByRole('textbox', { name: 'Caption' })).toBeFocused();
		await page.keyboard.type('The [old] bridge');
		expect(await noteText(page)).toContain('![The \\[old\\] bridge](img/#a.webp)');
		// Enter is done with it: what is typed next goes under the picture
		await page.keyboard.press('Enter');
		await page.keyboard.type('Under');
		expect((await noteText(page)).trimEnd()).toBe('Above\n\n![The \\[old\\] bridge](img/#a.webp)\nUnder');
		// Escape puts back the caption there was
		const caption = pictures(page).getByRole('button', { name: 'The [old] bridge' });
		await caption.click();
		await page.keyboard.press('Control+a');
		await page.keyboard.type('Another');
		await page.keyboard.press('Escape');
		await expect(caption).toBeVisible();
		expect(await noteText(page)).toContain('![The \\[old\\] bridge](img/#a.webp)');
		// and it is there after a reload, and locked, where it can't be written
		await lockNote(page);
		await expect(page.locator('.preview figcaption')).toHaveText('The [old] bridge');
		await expect(page.locator('.preview figure button')).toHaveCount(0);
		await page.reload();
		await expect(page.locator('figcaption')).toHaveText('The [old] bridge');
	});

	test('is taken back and done again as the rest of the note', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Above\n');
		await pastePicture(page);
		await pictures(page).locator('img').click();
		await pictures(page).getByRole('button', { name: 'Add a caption' }).click();
		await page.keyboard.type('One');
		await page.keyboard.press('Enter');
		await page.keyboard.press('Control+z');
		await expect.poll(() => noteText(page)).toContain('![](img/#a.webp)');
		await page.keyboard.press('Control+Shift+z');
		await expect.poll(() => noteText(page)).toContain('![One](img/#a.webp)');
		// one written by hand is drawn the same
		await expect(pictures(page).getByRole('button', { name: 'One' })).toBeVisible();
	});
});

test.describe('A picture under an item of a list', () => {
	test('goes under it when it is added there, moves with Tab, and stays there locked', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '- milk¦\n- eggs\n\nEnd');
		await pastePicture(page);
		expect(await noteText(page)).toMatch(/^- milk\n {2}!\[\]\(img\/#a\.webp\)\n- ?\n?- eggs/);
		const x = async () => (await page.locator('figure img').first().boundingBox())!.x;
		const inside = await x();
		await pictures(page).locator('img').click();
		await page.keyboard.press('Shift+Tab');
		expect(await noteText(page)).toContain('- milk\n![](img/#a.webp)\n');
		await expect.poll(x).toBeLessThan(inside);
		await page.keyboard.press('Tab');
		expect(await noteText(page)).toContain('- milk\n  ![](img/#a.webp)\n');
		await expect.poll(x).toBe(inside);
		await lockNote(page);
		await expect.poll(x).toBe(inside);
	});

	test('is drawn where the items above it say, as they change', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'one¦\n\nEnd');
		await pastePicture(page);
		const picture = (await noteText(page)).match(/!\[\]\(img\/#a\.webp\)/)![0];
		const hash = await page.locator('.cm-content').evaluate((el) => /[0-9a-f]{64}/.exec((el as unknown as { cmTile: { root: { view: { state: { doc: string } } } } }).cmTile.root.view.state.doc.toString())![0]);
		const line = picture.replace('#a', hash);
		const x = async () => Math.round((await page.locator('figure img').first().boundingBox())!.x);
		await setNote(page, `¦words\n ${line}\n\nEnd`);
		await expect(pictures(page)).toHaveCount(1);
		const out = await x();
		await page.keyboard.type('- ');
		await expect.poll(x).toBeGreaterThan(out);
		await page.keyboard.press('Control+z');
		await expect.poll(x).toBe(out);
	});

	test('keeps the list of numbers and of letters going', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'a. one¦');
		await pastePicture(page);
		await page.keyboard.type('two');
		await pastePicture(page, '#0a4');
		expect(await noteText(page)).toBe('a. one\n   ![](img/#a.webp)\nb. two\n   ![](img/#b.webp)\nc. ');
		await setNote(page, '1. one\n   a. in¦\n   b. two\n2. end');
		await pastePicture(page);
		expect(await noteText(page)).toMatch(/^1\. one\n {3}a\. in\n {6}!\[\]\(img\/#a\.webp\)\n {3}b\. \n {3}c\. two\n2\. end$/);
	});
});

test.describe('A note saved as a file', () => {
	test('has its pictures with it, in a zip whose Markdown shows them, and comes back', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Trip\n\n- first¦\n\nEnd');
		await pastePicture(page, '#c03', 400, 200);
		await pictures(page).locator('img').click();
		await pictures(page).getByRole('button', { name: 'Add a caption' }).click();
		await page.keyboard.type('The bridge');
		await page.keyboard.press('Enter');
		await page.keyboard.press('Control+End');
		await page.keyboard.press('Enter');
		await pastePicture(page, '#0a4', 200, 200);
		const grip = page.getByRole('slider', { name: 'Picture width' }).last();
		await pictures(page).last().locator('img').click();
		await grip.press('Home');
		await expect.poll(() => noteText(page)).toContain('![](img/#b.webp) <!-- pallino: width=20% -->');

		const markdown = await saveAs(page, 'Save as Markdown');
		expect(markdown.name).toMatch(/\.zip$/);
		const files = unzipSync(markdown.bytes);
		const names = Object.keys(files);
		expect(names.filter((n) => n.endsWith('.md'))).toHaveLength(1);
		expect(names.filter((n) => /^img\/[0-9a-f]{64}\.webp$/.test(n))).toHaveLength(2);
		const text = strFromU8(files[names.find((n) => n.endsWith('.md'))!]);
		// standard Markdown: the caption and the path, without what only Pallino reads
		expect(text).toMatch(/- first\n {2}!\[The bridge\]\(img\/[0-9a-f]{64}\.webp\)/);
		expect(text).not.toContain('<!--');
		for (const [, path] of text.matchAll(/\]\((img\/[^)]+)\)/g)) expect(files[path].length).toBeGreaterThan(20);

		const pallino = await saveAs(page, 'Save as .pallino');
		const own = unzipSync(pallino.bytes);
		const ownText = strFromU8(own[Object.keys(own).find((n) => n.endsWith('.pallino'))!]);
		expect(ownText).toContain('<!-- pallino: width=20% -->');

		// given back to a Pallino that has nothing of it
		await page.goto('/profile');
		await page.getByRole('button', { name: 'Erase everything' }).click();
		await page.getByRole('button', { name: 'Erase', exact: true }).click();
		const welcome = page.getByRole('dialog', { name: 'Welcome to Pallino' });
		await expect(welcome).toBeVisible();
		await welcome.getByLabel('First name').fill('Gabriele');
		await welcome.getByLabel('Last name').fill('Groppo');
		await welcome.getByRole('button', { name: 'Start empty' }).click();
		await expect(welcome).toBeHidden();
		await page.goto('/profile');
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('button', { name: 'Import notes…' }).click();
		await (await chooser).setFiles({ name: markdown.name, mimeType: 'application/zip', buffer: markdown.bytes });
		await expect(page.getByText(/Imported 1 note/)).toBeVisible();
		await page.goto('/notes?view=all');
		await page.locator('[data-note]').first().click();
		await expect(page.locator('figure img')).toHaveCount(2);
		await expect.poll(() => page.locator('figure img').first().evaluate((i) => (i as HTMLImageElement).naturalWidth)).toBe(400);
		await expect(page.locator('figure').first()).toContainText('The bridge');
	});

	test('is the file alone when it has none, and says when a picture isn’t to be had', async ({ page }) => {
		await openNewNote(page, 'a. one\nb. two');
		const alone = await saveAs(page, 'Save as Markdown');
		expect(alone.name).toBe('field-notes.md');
		expect(alone.bytes.toString()).toBe('Field notes\n\na. one  \nb. two\n');
		await setNote(page, `Lost\n\n![Gone](img/${'d'.repeat(64)}.webp)`);
		const lost = await saveAs(page, 'Save as Markdown');
		expect(Object.keys(unzipSync(lost.bytes))).toEqual([expect.stringMatching(/\.md$/)]);
		await expect(page.getByText('Saved without a picture that couldn’t be downloaded')).toBeVisible();
	});
});
