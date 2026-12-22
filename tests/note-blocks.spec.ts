import { expect, test, type Locator, type Page } from '@playwright/test';
import { lockNote, markdownMode, noteText, openNewNote, setNote } from './helpers';

/* A block selected whole by its handle, with its outline and its menu; and a callout taken off, with its "[!NOTE]". */

const line = (page: Page, words: string | RegExp) => page.locator('.cm-line').filter({ hasText: words }).first();
const outline = (page: Page) => page.locator('.cm-picked');
const inMenu = (page: Page, name: string) => page.getByRole('menuitem', { name });

/** A click, no drag, on the handle of the block [words] are in. */
async function pick(page: Page, words: Locator) {
	await words.hover();
	await page.getByRole('button', { name: 'Move text', exact: true }).click();
	await expect(page.getByRole('menu', { name: 'Block' })).toBeVisible();
}

const callout = '> [!NOTE]\n> ```java\n> \tint var = 0;\n> ```\n> after **bold**';
const without = '```java\n\tint var = 0;\n```\nafter **bold**';

test.describe('The handle of a block', () => {
	test('selects a callout, drawn and outlined as it is, and its menu takes it off in one step', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `Start\n\n${callout}\n\nEnd`);
		const box = page.locator('.cm-live-callout');
		await pick(page, line(page, 'int var'));
		await expect(outline(page)).toHaveCount(1);
		await expect(page.locator('.cm-content')).not.toContainText('[!NOTE]');
		// around the whole of it, and the menu under it
		const first = (await box.first().boundingBox())!;
		const last = (await box.last().boundingBox())!;
		const around = (await outline(page).boundingBox())!;
		expect(Math.abs(around.y - first.y)).toBeLessThan(3);
		expect(Math.abs(around.y + around.height - last.y - last.height)).toBeLessThan(3);
		expect((await page.getByRole('menu').boundingBox())!.y).toBeGreaterThan(last.y + last.height);
		await inMenu(page, 'Remove callout').click();
		expect(await noteText(page)).toBe(`Start\n\n${without}\n\nEnd`);
		await expect(outline(page)).toHaveCount(0);
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe(`Start\n\n${callout}\n\nEnd`);
	});

	test('keeps the block selected as its menu closes: Esc leaves it, Enter writes at its end, Delete takes it away', async ({ page }) => {
		await openNewNote(page, 'x');
		const text = `Start\n\n${callout}\n\nEnd`;
		await setNote(page, text);
		const again = async () => {
			await line(page, /^Start$/).click();
			await pick(page, line(page, 'int var'));
			await page.keyboard.press('Escape');
			await expect(page.getByRole('menu')).toHaveCount(0);
			await expect(outline(page)).toHaveCount(1);
		};
		await again();
		await page.keyboard.press('Escape');
		await expect(outline(page)).toHaveCount(0);
		await expect(page.locator('.cm-content')).toBeFocused();
		await again();
		await page.keyboard.press('Enter');
		expect(await noteText(page)).toBe(text);
		await page.keyboard.type('!');
		expect(await noteText(page)).toBe(text.replace('**bold**', '**bold**!'));
		await page.keyboard.press('Control+z');
		await again();
		await page.keyboard.press('Delete');
		expect(await noteText(page)).toBe('Start\n\nEnd');
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe(text);
		await again();
		await line(page, /^End$/).click();
		await expect(outline(page)).toHaveCount(0);
	});

	test('makes a callout of a paragraph or of an item with what is under it, and copies as it is written', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Words\n\n- item\n  - child\n- other');
		await pick(page, line(page, /item/));
		await inMenu(page, 'Copy').click();
		await expect(outline(page)).toHaveCount(1);
		// what was copied, pasted
		await setNote(page, 'Words\n\n');
		await page.keyboard.press('Control+v');
		await expect.poll(() => noteText(page)).toBe('Words\n\n- item\n  - child');
		await setNote(page, 'Words\n\n- item\n  - child\n- other');
		await pick(page, line(page, /^Words$/));
		await inMenu(page, 'Callout').click();
		expect(await noteText(page)).toBe('> [!NOTE]\n> Words\n\n- item\n  - child\n- other');
	});

	test('is still selected when its menu closes at once, wherever the keyboard was', async ({ page }) => {
		await openNewNote(page, 'x');
		const table = '| A | B |\n| --- | --- |\n| 1 | 2 |';
		const text = `Start\n\n${table}\n\nEnd`;
		for (const from of ['the text', 'a cell', 'the title']) for (const [on, left] of [[page.locator('.cm-live-table-wrap'), 'Start\n\nEnd'], [line(page, /^Start$/), `${table}\n\nEnd`]] as const) {
			await setNote(page, text);
			if (from === 'a cell') await page.locator('.cm-live-table-wrap td').first().click();
			else if (from === 'the title') await page.locator('.note-title').click();
			else await line(page, /^End$/).click();
			await on.hover();
			await page.getByRole('button', { name: 'Move text', exact: true }).click();
			await page.keyboard.press('Escape');
			await page.keyboard.press('Delete');
			expect(await noteText(page), from).toBe(left);
		}
	});

	test('an item that ends with a picture goes away alone, however soon after its menu', async ({ page }) => {
		await openNewNote(page, 'x');
		const picture = `![](img/${'a'.repeat(64)}.webp)`;
		for (let i = 0; i < 5; i++) {
			await setNote(page, `Start\n\n- one\n  ${picture}\n- two\n\nEnd`);
			await line(page, /one$/).hover();
			await page.getByRole('button', { name: 'Move text', exact: true }).click();
			await page.keyboard.press('Escape');
			await page.keyboard.press('Delete');
			expect(await noteText(page)).toBe('Start\n\n- two\n\nEnd');
		}
	});

	test('a callout written in a formula is of the formula', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Start\n\n$$\nx\n> [!NOTE] T\n> y\n$$\n\nEnd');
		// drawn a moment later: the handle goes, until the mouse moves again
		await expect(page.locator('.cm-live-embed .katex-display')).toBeVisible();
		await page.locator('.cm-live-embed').hover();
		await page.getByRole('button', { name: 'Move text', exact: true }).click();
		await expect(page.getByRole('menu', { name: 'Block' }).getByRole('menuitem', { name: 'Callout', exact: true })).toBeVisible();
	});

	test('never takes away more than its block, over a block of code still open', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Words\n\n```js\nconst a = 1;\n\nmore');
		await pick(page, line(page, /^Words$/));
		await inMenu(page, 'Delete').click();
		expect(await noteText(page)).toBe('```js\nconst a = 1;\n\nmore');
	});

	test('works on tables, code and formulas too, in Live and in Markdown, and alone in its note', async ({ page }) => {
		await openNewNote(page, 'x');
		const blocks = ['| A | B |\n| --- | --- |\n| 1 | 2 |', '```js\nconst a = 1;\n```', '$$\nx^2\n$$'];
		await setNote(page, `Start\n\n${blocks.join('\n\n')}`);
		for (const [i, on] of [page.locator('.cm-live-table-wrap'), line(page, 'const a'), page.locator('.katex-display')].entries()) {
			await pick(page, on);
			await expect(outline(page)).toHaveCount(1);
			await inMenu(page, 'Delete').click();
			expect(await noteText(page)).toBe(`Start\n\n${blocks.filter((_, n) => n !== i).join('\n\n')}`);
			await page.keyboard.press('Control+z');
		}
		await setNote(page, callout);
		await markdownMode(page);
		await pick(page, line(page, 'int var'));
		await expect(outline(page)).toHaveCount(1);
		await inMenu(page, 'Remove callout').click();
		expect(await noteText(page)).toBe(without);
	});
});

test.describe('A callout taken off', () => {
	for (const live of [true, false]) test(`leaves nothing of its "[!NOTE]", from the words selected: ${live ? 'Live' : 'Markdown'}`, async ({ page }) => {
		await openNewNote(page, 'x');
		if (!live) await markdownMode(page);
		const bar = page.getByRole('toolbar', { name: 'Formatting' });
		const more = async (name: string) => {
			await bar.getByRole('button', { name: 'More formatting' }).click();
			await page.locator('.drop').getByRole('menuitemcheckbox', { name }).click();
		};
		const text = async (name: string) => {
			await bar.getByRole('button', { name: 'Heading' }).click();
			await page.locator('.drop').getByRole('menuitemcheckbox', { name }).click();
		};
		const titled = '> [!TIP]- A title\n> one\n> - two';
		for (const [by, left] of [[() => more('Remove callout'), 'A title\none\n- two'], [() => more('Quote'), 'A title\none\n- two'], [() => text('Text'), 'A title\none\ntwo']] as const) {
			await setNote(page, titled);
			await page.locator('.cm-content').click();
			await page.keyboard.press('Control+a');
			await by();
			expect(await noteText(page)).toBe(left);
			await page.keyboard.press('Control+z');
			expect(await noteText(page)).toBe(titled);
		}
		// with the cursor in it, and only its body selected
		await setNote(page, `${callout}\n\nEnd`);
		await line(page, 'after').click();
		await more('Remove callout');
		expect(await noteText(page)).toBe(`${without}\n\nEnd`);
		await page.keyboard.press('Control+z');
		await line(page, 'after').click();
		await page.keyboard.press('End');
		await page.keyboard.press('Shift+ArrowUp');
		await more('Quote');
		expect(await noteText(page)).toBe(`${without}\n\nEnd`);
	});

	test('is not what a heading or a list asked for in it does', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '> [!NOTE] Title\n> one\n> two');
		await page.locator('.cm-content').click();
		await page.keyboard.press('Control+a');
		await page.getByRole('toolbar', { name: 'Formatting' }).getByRole('button', { name: 'Lists' }).click();
		await page.locator('.drop').getByRole('menuitemcheckbox', { name: 'Bulleted list' }).click();
		expect(await noteText(page)).toBe('> [!NOTE] Title\n> - one\n> - two');
	});

	test('is offered by the menu of the words selected', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `${callout}\n\nEnd`);
		await line(page, 'after').dblclick({ position: { x: 60, y: 12 } });
		await line(page, 'after').click({ button: 'right', position: { x: 60, y: 12 } });
		await inMenu(page, 'Remove callout').click();
		expect(await noteText(page)).toBe(`${without}\n\nEnd`);
	});

	test('nothing of this is in a locked note', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `${callout}\n\nEnd`);
		await lockNote(page);
		await page.getByText('after').hover();
		await expect(page.locator('.cm-moveHandle')).toHaveCount(0);
	});
});
