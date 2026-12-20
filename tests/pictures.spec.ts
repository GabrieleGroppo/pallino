import { readFileSync } from 'node:fs';
import { expect, test, type Page } from '@playwright/test';
import { lockNote, markdownMode, start, unlockNote } from './helpers';

/* Pictures added to a note: chosen, pasted, dropped; kept in this browser, drawn, and exported with the notes. */

/** A picture of [width] × [height], half a colour and half see-through, as a PNG. */
async function png(page: Page, width: number, height: number, colour = '#c03'): Promise<Buffer> {
	const bytes = await page.evaluate(
		async ([w, h, c]) => {
			const canvas = new OffscreenCanvas(w as number, h as number);
			const ctx = canvas.getContext('2d')!;
			ctx.fillStyle = c as string;
			ctx.fillRect(0, 0, (w as number) / 2, h as number);
			return [...new Uint8Array(await (await canvas.convertToBlob({ type: 'image/png' })).arrayBuffer())];
		},
		[width, height, colour] as const
	);
	return Buffer.from(bytes);
}

/** The note written as Markdown: a picture's line is as it is written (Live draws it, as locked). */
async function edit(page: Page) {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	await unlockNote(page);
	await markdownMode(page);
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+End');
}

const bar = (page: Page) => page.getByRole('toolbar', { name: 'Formatting' });
const shown = (page: Page) => page.locator('.preview figure img');
const size = (page: Page, i = 0) => shown(page).nth(i).evaluate((img) => [(img as HTMLImageElement).naturalWidth, (img as HTMLImageElement).naturalHeight]);

test.describe('Pictures of a note', () => {
	test('Live resizes a picture in one undo step, keeps proportions and remembers its width', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		await unlockNote(page);
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+End');
		const chooser = page.waitForEvent('filechooser');
		await bar(page).getByRole('button', { name: 'Picture' }).click();
		await (await chooser).setFiles({ name: 'photo.png', mimeType: 'image/png', buffer: await png(page, 800, 400) });
		const grip = page.getByRole('slider', { name: 'Picture width' });
		const img = page.locator('.cm-live-picture img');
		await expect(img).toBeVisible();
		await img.hover();
		const full = (await img.boundingBox())!.width;
		const handle = (await grip.boundingBox())!;
		const x = handle.x + handle.width / 2, y = handle.y + handle.height / 2;
		await page.mouse.move(x, y);
		await page.mouse.down();
		await page.mouse.move(x - full / 8, y, { steps: 4 });
		await expect(grip).toHaveAttribute('aria-valuenow', '75');
		await page.keyboard.press('Escape');
		await page.mouse.up();
		await expect(grip).toHaveAttribute('aria-valuenow', '100');
		await page.mouse.move(x, y);
		await page.mouse.down();
		await page.mouse.move(x - full / 4, y, { steps: 10 });
		await page.mouse.up();
		await expect(grip).toHaveAttribute('aria-valuenow', '50');
		await page.keyboard.press('Control+z');
		await expect(grip).toHaveAttribute('aria-valuenow', '100');
		await page.keyboard.press('Control+Shift+z');
		await expect(grip).toHaveAttribute('aria-valuenow', '50');
		await grip.focus();
		await page.keyboard.press('ArrowRight');
		await page.keyboard.press('ArrowRight');
		await expect(grip).toHaveAttribute('aria-valuenow', '60');
		await lockNote(page);
		await expect(grip).toHaveCount(0);
		await page.reload();
		await expect(shown(page)).toBeVisible();
		const result = (await img.boundingBox())!;
		expect(result.width / full).toBeCloseTo(0.6);
		expect(result.width / result.height).toBeCloseTo(2);
		expect(await size(page)).toEqual([800, 400]);
		await unlockNote(page);
		await grip.dblclick();
		await expect(grip).toHaveAttribute('aria-valuenow', '100');
		await markdownMode(page);
		await expect(page.locator('.cm-content')).not.toContainText('pallino: width');
	});

	test('one chosen is a line of its own, made smaller, drawn and kept', async ({ page }) => {
		await edit(page);
		const picture = await png(page, 3000, 1500);
		const chooser = page.waitForEvent('filechooser');
		await bar(page).getByRole('button', { name: 'Picture' }).click();
		await (await chooser).setFiles({ name: 'photo.png', mimeType: 'image/png', buffer: picture });
		const line = page.locator('.cm-line').filter({ hasText: /^!\[\]\(img\/[0-9a-f]{64}\.webp\)$/ });
		await expect(line).toHaveCount(1);
		// writing goes on under it
		await expect(page.locator('.cm-content')).toBeFocused();
		await page.keyboard.type('After it');
		await lockNote(page);
		await expect(shown(page)).toBeVisible();
		await expect.poll(() => size(page)).toEqual([2048, 1024]);
		await expect(page.locator('.preview')).toContainText('After it');
		// its name is the hash of its bytes
		const [name, hash] = await page.evaluate(async () => {
			const cache = await caches.open('pallino-pictures-1');
			const [key] = await cache.keys();
			const bytes = await (await cache.match(key))!.arrayBuffer();
			const digest = [...new Uint8Array(await crypto.subtle.digest('SHA-256', bytes))];
			return [key.url.split('/').pop()!, digest.map((b) => b.toString(16).padStart(2, '0')).join('')];
		});
		expect(name).toBe(`${hash}.webp`);
		await page.reload();
		await expect.poll(() => size(page)).toEqual([2048, 1024]);
	});

	test('several at once; what is no picture is said, and nothing of it is written', async ({ page }) => {
		await edit(page);
		const [a, b] = [await png(page, 40, 30, '#0a0'), await png(page, 30, 40, '#00a')];
		const chooser = page.waitForEvent('filechooser');
		await bar(page).getByRole('button', { name: 'Picture' }).click();
		await (await chooser).setFiles([
			{ name: 'a.png', mimeType: 'image/png', buffer: a },
			{ name: 'not.png', mimeType: 'image/png', buffer: Buffer.from('not a picture') },
			{ name: 'b.png', mimeType: 'image/png', buffer: b }
		]);
		await expect(page.getByText('Couldn’t add that picture')).toBeVisible();
		await expect(page.locator('.cm-line').filter({ hasText: '![](img/' })).toHaveCount(2);
		await lockNote(page);
		await expect(shown(page)).toHaveCount(2);
		await expect.poll(() => size(page, 0)).toEqual([40, 30]);
		await expect.poll(() => size(page, 1)).toEqual([30, 40]);
	});

	test('where WebP can’t be written (Safari), a photo is a JPEG and a see-through picture a PNG', async ({ page }) => {
		// what Safari does with a type it can't write: a PNG
		await page.addInitScript(() => {
			const write = OffscreenCanvas.prototype.convertToBlob;
			OffscreenCanvas.prototype.convertToBlob = function (o) {
				return write.call(this, o?.type === 'image/webp' ? { type: 'image/png' } : o);
			};
		});
		await edit(page);
		const clear = await png(page, 40, 20);
		const solid = Buffer.from(
			await page.evaluate(async () => {
				const canvas = new OffscreenCanvas(60, 20);
				const ctx = canvas.getContext('2d')!;
				ctx.fillStyle = '#08c';
				ctx.fillRect(0, 0, 60, 20);
				return [...new Uint8Array(await (await canvas.convertToBlob({ type: 'image/png' })).arrayBuffer())];
			})
		);
		const chooser = page.waitForEvent('filechooser');
		await bar(page).getByRole('button', { name: 'Picture' }).click();
		await (await chooser).setFiles([
			{ name: 'clear.png', mimeType: 'image/png', buffer: clear },
			{ name: 'solid.png', mimeType: 'image/png', buffer: solid }
		]);
		const lines = page.locator('.cm-line').filter({ hasText: '![](img/' });
		await expect(lines).toHaveCount(2);
		expect((await lines.allTextContents()).map((l) => l.replace(/[0-9a-f]{64}/, ''))).toEqual(['![](img/.png)', '![](img/.jpg)']);
		await lockNote(page);
		await expect.poll(() => size(page, 0)).toEqual([40, 20]);
		await expect.poll(() => size(page, 1)).toEqual([60, 20]);
	});

	test('one pasted or dropped is added; words pasted are words', async ({ page, browserName }) => {
		test.skip(browserName !== 'chromium', 'a paste made by a script carries its files in Chromium');
		await edit(page);
		const bytes = [...(await png(page, 20, 10))];
		const send = (type: 'paste' | 'drop', text?: string) =>
			page.locator('.cm-content').evaluate(
				(el, [type, bytes, text]) => {
					const data = new DataTransfer();
					data.items.add(new File([new Uint8Array(bytes as number[])], 'p.png', { type: 'image/png' }));
					if (text) data.setData('text/plain', text as string);
					const box = el.getBoundingClientRect();
					el.dispatchEvent(
						type === 'paste'
							? new ClipboardEvent('paste', { clipboardData: data, bubbles: true, cancelable: true })
							: new DragEvent('drop', { dataTransfer: data, bubbles: true, cancelable: true, clientX: box.x + 5, clientY: box.y + 5 })
					);
				},
				[type, bytes, text ?? ''] as const
			);
		const pictures = page.locator('.cm-line').filter({ hasText: '![](img/' });
		await send('paste');
		await expect(pictures).toHaveCount(1);
		await send('drop');
		await expect(pictures).toHaveCount(2);
		// a cell of a spreadsheet comes with a picture of itself: it is its words
		await send('paste', 'a cell');
		await page.waitForTimeout(400);
		await expect(pictures).toHaveCount(2);
	});

	test('go with the notes in the zip, come back with it, and go with Erase', async ({ page }) => {
		await edit(page);
		const picture = await png(page, 50, 50);
		const chooser = page.waitForEvent('filechooser');
		await bar(page).getByRole('button', { name: 'Picture' }).click();
		await (await chooser).setFiles({ name: 'p.png', mimeType: 'image/png', buffer: picture });
		await expect(page.locator('.cm-line').filter({ hasText: '![](img/' })).toHaveCount(1);
		await lockNote(page);
		await expect(shown(page)).toBeVisible();
		await page.goto('/profile');
		const down = page.waitForEvent('download');
		await page.getByRole('button', { name: 'All notes as .pallino (.zip)' }).click();
		const zip = readFileSync(await (await down).path());
		// erased: the picture goes from this browser too
		await page.getByRole('button', { name: 'Erase everything' }).click();
		await page.getByRole('button', { name: 'Erase', exact: true }).click();
		await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeVisible();
		await expect.poll(() => page.evaluate(() => caches.has('pallino-pictures-1'))).toBe(false);
		const welcome = page.getByRole('dialog', { name: 'Welcome to Pallino' });
		await welcome.getByLabel('First name').fill('Gabriele');
		await welcome.getByLabel('Last name').fill('Groppo');
		await welcome.getByRole('button', { name: 'Start empty' }).click();
		await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeHidden();
		await page.goto('/profile');
		const back = page.waitForEvent('filechooser');
		await page.getByRole('button', { name: 'Import notes…' }).click();
		await (await back).setFiles({ name: 'notes.zip', mimeType: 'application/zip', buffer: zip });
		await expect(page.getByText(/Imported [1-9]\d* notes/)).toBeVisible();
		await page.goto('/notes?view=all');
		await page.locator('[data-note][aria-label="Passport renewal"]').click();
		// erased, the browser forgot it was locked: it opens to write, and the picture is seen locked again
		await lockNote(page);
		await expect.poll(() => size(page)).toEqual([50, 50]);
	});
});

test('Add keeps a new picture editable before saving and reopening', async ({ page }) => {
	await start(page, false);
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('Photo notes');
	await page.keyboard.press('Control+End');
	const chooser = page.waitForEvent('filechooser');
	await bar(page).getByRole('button', { name: 'Picture' }).click();
	await (await chooser).setFiles({ name: 'camera.png', mimeType: 'image/png', buffer: await png(page, 600, 300) });
	const grip = add.getByRole('slider', { name: 'Picture width' });
	await grip.press('Home');
	await expect(grip).toHaveAttribute('aria-valuenow', '20');
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: 'Photo notes' })).toBeVisible();
	await page.reload();
	await expect(page.locator('.cm-live-picture img')).toBeVisible();
	await markdownMode(page);
	await expect(page.locator('.cm-content')).toContainText(/!\[\]\(img\/\w+\.webp\) <!-- pallino: width=20% -->/);
});

test('a picture stays on the page, can be selected as a unit and is never opened by a click', async ({ page, context }) => {
	await start(page, false);
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('Photo journal');
	await page.keyboard.press('Control+End');
	const chooser = page.waitForEvent('filechooser');
	await bar(page).getByRole('button', { name: 'Picture' }).click();
	await (await chooser).setFiles({ name: 'book.png', mimeType: 'image/png', buffer: await png(page, 600, 300) });
	await expect(add.locator('.cm-live-picture img')).toBeVisible();
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: 'Photo journal' })).toBeVisible();
	const url = page.url();
	const image = page.locator('.cm-live-picture img');
	const selected = page.locator('.cm-live-picture.selected .media');
	await image.click();
	await expect(selected).toHaveCSS('outline-style', 'solid');
	expect((await selected.boundingBox())!.height).toBeCloseTo((await image.boundingBox())!.height, 0);
	await expect(page.locator('.cm-cursor')).toHaveCount(0);
	await expect(page.locator('.cm-selectionLayer')).toBeHidden();
	await page.keyboard.press('Control+b');
	await expect(selected).toBeVisible();
	await expect(page.locator('.cm-content')).not.toContainText('img/');
	await page.keyboard.press('Enter');
	await page.keyboard.type('After');
	await expect(image).toBeVisible();
	await expect(selected).toHaveCount(0);
	await expect(page.locator('.cm-cursor')).toHaveCount(1);
	await page.keyboard.press('Home');
	await page.keyboard.press('Backspace');
	await expect(selected).toBeVisible();
	await page.keyboard.press('ArrowUp');
	await expect(selected).toHaveCount(0);
	await page.keyboard.press('ArrowDown');
	await expect(selected).toBeVisible();
	await expect(page.locator('.cm-cursor')).toHaveCount(0);
	await page.keyboard.press('Delete');
	await expect(image).toHaveCount(0);
	await expect(page.locator('.cm-content')).toContainText('After');
	await page.keyboard.press('Control+z');
	await expect(image).toBeVisible();
	await lockNote(page);
	await image.click();
	await expect(page).toHaveURL(url);
	expect(context.pages()).toEqual([page]);
	await expect(image).toBeVisible();
	await markdownMode(page);
	await expect(page.locator('.cm-content')).toContainText(/!\[\]\(img\/\w+\.webp\)/);
});
