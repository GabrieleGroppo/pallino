import { expect, test, type Page } from '@playwright/test';
import { lockNote, markdownMode, noteText, openNewNote, setNote } from './helpers';

/* A quote: its paragraph beside one line, however many rows it takes; the styles of words in it, and no blocks. */

const LONG = 'Words of a paragraph long enough to go on for a few rows of the note, with **bold**, `code`, _more_ and $x^2$ in it. '.repeat(4).trim();

/** Where each row of the quoted words starts and which of the lines beside them the rows are next to, in pixels. */
const rows = (page: Page, words: string) => page.evaluate((words) => {
	const line = [...document.querySelectorAll<HTMLElement>('.cm-line')].find((l) => l.textContent!.includes(words))!;
	const text = line.getBoundingClientRect();
	const range = document.createRange();
	const lefts = new Set<number>();
	const walk = document.createTreeWalker(line, NodeFilter.SHOW_TEXT);
	for (let n = walk.nextNode(); n; n = walk.nextNode()) {
		if ((n.parentElement as Element).closest('.cm-live-quote-mark, .katex')) continue;
		range.selectNodeContents(n);
		for (const r of range.getClientRects()) if (r.width > 1) lefts.add(Math.round((r.left - text.left) * 2) / 2);
	}
	const style = getComputedStyle(line);
	return { first: Math.min(...lefts), height: text.height, bar: style.backgroundImage.includes('gradient'), size: style.backgroundSize, at: style.backgroundPosition, padding: style.paddingLeft };
}, words);

/** The lines of a quote, one against the other: their boxes, that the line beside them fills. */
const boxes = (page: Page) => page.locator('.cm-live-quoted').evaluateAll((all) => all.map((l) => l.getBoundingClientRect()).map((r) => [Math.round(r.top * 10) / 10, Math.round(r.bottom * 10) / 10]));

async function type(page: Page, ...what: string[]) {
	for (const w of what) await (/^(Enter|Shift\+Enter|Backspace|End|Home|Control\+z)$/.test(w) ? page.keyboard.press(w) : page.keyboard.type(w));
}

test.describe('A quote', () => {
	test('has one line beside all the rows of its paragraph, that stay where they are as it is written', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `¦Start\n\n> ${LONG}\n> Second line\n> \n> Third\n\nEnd`);
		await page.locator('.cm-line', { hasText: 'Start' }).click();
		const before = await rows(page, 'Words of a paragraph');
		// three rows at least, all of them past the line
		expect(before.height).toBeGreaterThan(80);
		expect(before).toMatchObject({ first: 18, bar: true, size: '18px 100%', padding: '18px' });
		const lines = await boxes(page);
		expect(lines).toHaveLength(4);
		// no room between a line and the next: the line beside them is one
		for (let i = 1; i < lines.length; i++) expect(Math.abs(lines[i][0] - lines[i - 1][1])).toBeLessThan(0.6);
		// written in, its ">" is between the line and the words, and nothing moves sideways
		for (const words of ['Words of a paragraph', 'Second line']) {
			await page.locator('.cm-line', { hasText: words }).click({ position: { x: 60, y: 14 } });
			await expect(page.locator('.cm-live-quote-mark')).toHaveText('> ');
			const now = await rows(page, words);
			expect(now).toMatchObject({ bar: true, padding: '18px' });
			expect(Math.abs(now.first - 18)).toBeLessThan(0.8);
			const mark = (await page.locator('.cm-live-quote-mark').boundingBox())!;
			const line = (await page.locator('.cm-line', { hasText: words }).boundingBox())!;
			expect(mark.x - line.x).toBeGreaterThan(3);
			expect(mark.x + mark.width - line.x).toBeLessThan(18.6);
		}
		await page.setViewportSize({ width: 390, height: 844 });
		expect(await rows(page, 'Words of a paragraph')).toMatchObject({ bar: true, padding: '18px' });
		await lockNote(page);
		expect(await rows(page, 'Words of a paragraph')).toMatchObject({ first: 18, bar: true, padding: '18px' });
		await expect(page.locator('.cm-live-quote-mark')).toHaveCount(0);
	});

	test('in a quote, and in a callout, has its own line', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `> One\n> > ${LONG}\n\n> [!NOTE] T\n> word\n> > inner words\n> last\n\nEnd`);
		await page.locator('.cm-line', { hasText: 'End' }).click();
		expect(await rows(page, 'Words of a paragraph')).toMatchObject({ first: 36, size: '36px 100%', at: '0px 0px' });
		const closed = await rows(page, 'inner words');
		expect(closed).toMatchObject({ first: 34, size: '18px 100%', at: '16px 0px' });
		// in the callout being written every ">" shows, and the words are after them
		await page.locator('.cm-line', { hasText: 'last' }).click();
		expect(await rows(page, 'inner words')).toMatchObject({ size: '18px 100%', at: '34px 0px', padding: '52px' });
		expect(Math.abs((await rows(page, 'inner words')).first - 52)).toBeLessThan(0.8);
		await page.locator('.cm-line', { hasText: 'inner words' }).click();
		expect(Math.abs((await rows(page, 'inner words')).first - 52)).toBeLessThan(0.8);
		await page.locator('.cm-line', { hasText: 'Words of a paragraph' }).click();
		expect(Math.abs((await rows(page, 'Words of a paragraph')).first - 36)).toBeLessThan(0.8);
	});

	test('draws the styles of its words, and no heading, list, box, code or formula block', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'Start¦\n\n> a **b** and $x^2$\n> # no title\n> - no item\n> - [ ] no box\n> ```js\n> const a = 1;\n> ```\n> $$\n> y\n> $$');
		const note = page.locator('.cm-content');
		await expect(note.locator('.cm-live-bold')).toHaveText('b');
		await expect(note.locator('.katex')).toHaveCount(1);
		await expect(note).toContainText('# no title');
		await expect(note).toContainText('- no item');
		await expect(note.locator('.cm-live-code, .cm-live-box, .cm-live-in-h1, .cm-live-dot, table')).toHaveCount(0);
	});

	for (const live of [true, false]) test(`goes on with Enter, and with all the lines pasted in it: ${live ? 'Live' : 'Markdown'}`, async ({ page }) => {
		await openNewNote(page, 'x');
		if (!live) await markdownMode(page);
		for (const [before, keys, after] of [
			['> one¦', ['Enter', 'two'], '> one\n> two'],
			['> one¦ two', ['Enter'], '> one\n> two'],
			['> one¦', ['Shift+Enter', 'two'], '> one\n> two'],
			['> > one¦', ['Enter', 'two'], '> > one\n> > two'],
			['>one¦', ['Enter', 'two'], '>one\n> two'],
			// it holds words: a "- " or a fence in it starts nothing
			['> - one¦', ['Enter', 'two'], '> - one\n> two'],
			['> ```js¦', ['Enter', 'two'], '> ```js\n> two'],
			// two paragraphs in it, and out of it at the second empty line, apart from what comes next
			['> one¦', ['Enter', 'Enter', 'two'], '> one\n> \n> two'],
			['> one¦\n\nEnd', ['Enter', 'Enter', 'Enter', 'out'], '> one\n\nout\n\nEnd'],
			// a ">" in code is of the code
			['```sh\n> one¦\n```', ['Enter', 'two'], '```sh\n> one\ntwo\n```']
		] as const) {
			await setNote(page, before);
			await type(page, ...keys);
			expect(await noteText(page), before + ' ' + keys.join(' ')).toBe(after);
		}
		const paste = (text: string) => page.evaluate((text) => {
			const data = new DataTransfer();
			data.setData('text/plain', text);
			document.activeElement!.dispatchEvent(new ClipboardEvent('paste', { clipboardData: data, bubbles: true, cancelable: true }));
		}, text);
		for (const [before, text, after] of [
			['> one ¦', 'two\nthree\n\nfour', '> one two\n> three\n> \n> four'],
			// blocks go under it, with a line for the cursor
			['> one¦\n\nEnd', '```js\nconst a = 1;\n```', '> one\n\n```js\nconst a = 1;\n```\n\n\nEnd'],
			['> one¦', '| a | b |\n| --- | --- |\n| 1 | 2 |', '> one\n\n| a | b |\n| --- | --- |\n| 1 | 2 |\n']
		]) {
			await setNote(page, before);
			await paste(text);
			expect(await noteText(page), before + ' < ' + text).toBe(after);
			await page.keyboard.press('Control+z');
			expect(await noteText(page)).toBe(before.replace('¦', ''));
		}
	});

	test('is not a place for blocks: the bar and "/" put them under it, or make of the line what is asked', async ({ page }) => {
		await openNewNote(page, 'x');
		const bar = async (list: string, name: string) => {
			await page.getByRole('toolbar', { name: 'Formatting' }).getByRole('button', { name: list }).click();
			await page.locator('.drop').getByRole('menuitemcheckbox', { name }).click();
		};
		for (const [before, list, name, after] of [
			['> one¦', 'Lists', 'Bulleted list', '- one'],
			['> one¦', 'Heading', 'Heading 2', '## one'],
			['> one¦\n\nEnd', 'More formatting', 'Table', '> one\n\n| Column | Column |\n| --- | --- |\n|  |  |\n\nEnd'],
			['> one¦\n\nEnd', 'More formatting', 'Code block', '```\none\n```\n\nEnd'],
			['> one¦\n\nEnd', 'More formatting', 'Callout', '> [!NOTE]\n> one\n\nEnd'],
			['- one¦', 'More formatting', 'Quote', '> one'],
			['> one¦', 'More formatting', 'Quote', 'one']
		]) {
			await setNote(page, before);
			await bar(list, name);
			expect(await noteText(page), `${before} ${name}`).toBe(after);
		}
		// a selection with a block in it: its words are quoted, the block stays as it is
		await setNote(page, '¦one\n\n```js\nconst a = 1;\n```\n\ntwo');
		await page.keyboard.press('Control+a');
		await bar('More formatting', 'Quote');
		expect(await noteText(page)).toBe('> one\n\n```js\nconst a = 1;\n```\n\n> two');
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe('one\n\n```js\nconst a = 1;\n```\n\ntwo');
		await setNote(page, '> one ¦\n\nEnd');
		await page.keyboard.type('/formula');
		await expect(page.locator('.cm-slash')).toBeVisible();
		await page.keyboard.press('Enter');
		expect(await noteText(page)).toBe('$$\none \n$$\n\nEnd');
	});

	test('keeps the numbers written in it, and a callout still has its lists', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '> 3. one\n> 7. two¦');
		await type(page, 'Enter', '9. three');
		expect(await noteText(page)).toBe('> 3. one\n> 7. two\n> 9. three');
		await setNote(page, '> [!NOTE] T\n> 1. one¦\n> 2. two');
		await type(page, 'Enter', 'new');
		expect(await noteText(page)).toBe('> [!NOTE] T\n> 1. one\n> 2. new\n> 3. two');
	});
});
