import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

/*
 * How writing feels, asked of the editor many times over: a click goes where it is, the arrows go through everything and
 * come back, the page stays still under what is typed, and nothing written is lost between two tabs, two ways of showing
 * the note, a keyboard that composes, a long note and a phone.
 */

/* eslint-disable @typescript-eslint/no-explicit-any */
const NOTE = [
	'# Title', '', 'Some words with $x^2$, **bold**, ==marked== and `code` to click on, long enough to go on a second line of the page when it is shown at its width, or nearly so.', '',
	'- one', '- two with **bold**', '  - under $a$', '- three', '', '- [ ] to do', '- [x] done', '', '> [!TIP] A callout', '> its **words**', '> more', '',
	'$$', '\\frac{a}{b}', '$$', '', '| a | b |', '| --- | --- |', '| 1 | 2 |', '', '```js', 'let a = 1;', 'let b = 2;', '```', '', '> a quote', '> of two lines', '',
	'1. first', '2. second', '', '## Part *two*', '', '---', '', 'The last words, _underlined_ and ~~struck~~.'
].join('\n');

const read = (page: Page) =>
	page.evaluate(() => {
		const view = (document.querySelector('.cm-content') as any).cmTile.root.view;
		const { head, anchor } = view.state.selection.main;
		const at = view.coordsAtPos(head);
		const box = document.querySelector('.write, .note-text')!.getBoundingClientRect();
		return {
			text: view.state.doc.toString() as string,
			head: head as number,
			anchor: anchor as number,
			line: view.state.doc.lineAt(head).number as number,
			lines: view.state.doc.lines as number,
			top: at ? (at.top as number) : null,
			bottom: at ? (at.bottom as number) : null,
			left: at ? (at.left as number) : null,
			boxTop: box.top,
			boxBottom: box.bottom,
			scroll: document.querySelector('.write')?.scrollTop ?? 0
		};
	});
const text = async (page: Page) => (await read(page)).text;

function watchErrors(page: Page): string[] {
	const errors: string[] = [];
	page.on('pageerror', (e) => errors.push(e.message));
	page.on('console', (m) => {
		if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errors.push(m.text());
	});
	return errors;
}

async function paste(page: Page, t: string) {
	await page.locator('.cm-content').focus();
	await page.keyboard.press('Control+a');
	await page.locator('.cm-content').evaluate((el, words) => {
		const view = (el as any).cmTile.root.view;
		view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: words }, selection: { anchor: words.length }, userEvent: 'input.paste' });
	}, t);
	expect(await text(page)).toBe(t);
}
async function open(page: Page, t = NOTE) {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	await page.locator('.cm-content').click();
	await paste(page, t);
	// formulas are drawn once KaTeX is there
	await page.waitForTimeout(500);
}
const mode = async (page: Page, name: 'Live' | 'Markdown' | 'Preview') => {
	await page.getByRole('button', { name: 'More', exact: true }).click();
	await page.getByRole('menuitemradio', { name: new RegExp(`^${name}`) }).click();
};

for (const way of ['Live', 'Markdown'] as const) {
	test(`a click on a word puts the cursor in it, and what is typed goes there: ${way}`, async ({ page }) => {
		const errors = watchErrors(page);
		await open(page);
		if (way === 'Markdown') await mode(page, 'Markdown');
		for (const word of ['Some', 'bold', 'marked', 'code', 'second', 'one', 'under', 'three', 'to do', 'done', 'words', 'more', 'let b', 'quote', 'first', 'Part', 'two', 'last', 'underlined', 'struck']) {
			await page.locator('.write').evaluate((el) => (el.scrollTop = 0));
			// away from it, its line drawn
			await page.keyboard.press('Control+Home');
			const find = () => page.locator('.cm-content').evaluate((el, w) => {
				const walk = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
				while (walk.nextNode()) {
					const i = walk.currentNode.textContent!.indexOf(w);
					if (i < 0) continue;
					walk.currentNode.parentElement!.scrollIntoView({ block: 'center' });
					const range = document.createRange();
					range.setStart(walk.currentNode, i + 1);
					range.collapse(true);
					const r = range.getBoundingClientRect();
					return { x: r.x, y: r.y + r.height / 2 };
				}
				return null;
			}, word);
			// in sight, then where it is once nothing moves: the lines that came in sight have been measured
			let at = await find();
			for (let i = 0; i < 12; i++) {
				await page.waitForTimeout(50);
				const now = await find();
				const moved = now?.y !== at?.y;
				at = now;
				if (!moved && i > 1) break;
			}
			if (!at) throw new Error(`${word} isn't there`);
			const before = await text(page);
			await page.mouse.click(at.x, at.y);
			await page.keyboard.type('Z');
			const now = await text(page);
			expect.soft(now, `a click in “${word}”`).toContain(`${word[0]}Z${word.slice(1)}`);
			await page.keyboard.press('Control+z');
			expect(await text(page)).toBe(before);
		}
		expect(errors).toEqual([]);
	});

	test(`the arrows go through the whole note and come back, the cursor always in sight: ${way}`, async ({ page }) => {
		const errors = watchErrors(page);
		await open(page);
		if (way === 'Markdown') await mode(page, 'Markdown');
		for (const [key, from, forwards] of [['ArrowDown', 'Control+Home', true], ['ArrowUp', 'Control+End', false], ['ArrowRight', 'Control+Home', true], ['ArrowLeft', 'Control+End', false]] as const) {
			await page.keyboard.press(from);
			let last = await read(page);
			let still = 0;
			const end = forwards ? last.text.length : 0;
			for (let i = 0; i < 900 && last.head !== end && still < 2; i++) {
				await page.keyboard.press(key);
				const now = await read(page);
				if (now.head === last.head) still++;
				else {
					still = 0;
					expect(forwards ? now.head > last.head : now.head < last.head, `${key} from ${last.head} to ${now.head}`).toBe(true);
				}
				if (now.top != null) {
					expect(now.top, `${key} at ${now.head}: over the page`).toBeGreaterThanOrEqual(now.boxTop - 1);
					expect(now.bottom!, `${key} at ${now.head}: under the page`).toBeLessThanOrEqual(now.boxBottom + 1);
				}
				last = now;
			}
			expect.soft(last.line, `${key} stops at ${last.head} of ${last.text.length}`).toBe(forwards ? last.lines : 1);
		}
		expect(errors).toEqual([]);
	});
}

test('the page stays still under what is typed, anywhere in a long note', async ({ page }) => {
	const errors = watchErrors(page);
	const long = Array.from({ length: 40 }, (_, i) => NOTE.replace('# Title', `# Title ${i}`)).join('\n\n');
	await open(page, long);
	const write = page.locator('.write');
	for (const part of [0.05, 0.3, 0.55, 0.8, 0.97]) {
		await write.evaluate((el, p) => (el.scrollTop = el.scrollHeight * p), part);
		await page.waitForTimeout(250);
		const line = page.locator('.cm-line').filter({ hasText: /^Some words with/ });
		const boxes = await line.evaluateAll((all) => all.map((e) => e.getBoundingClientRect()).map((r) => ({ x: r.x, y: r.y })));
		const seen = boxes.find((b) => b.y > 150 && b.y < 700);
		if (!seen) continue;
		await page.mouse.click(seen.x + 40, seen.y + 12);
		await page.waitForTimeout(150);
		const before = await read(page);
		await page.keyboard.type(' typing here ');
		const after = await read(page);
		expect.soft(Math.abs(after.scroll - before.scroll), `typing at ${part}`).toBeLessThan(2);
		expect.soft(Math.abs(after.top! - before.top!), `the line typed at ${part}`).toBeLessThan(32);
		expect(after.text).toContain(' typing here ');
	}
	expect(errors).toEqual([]);
});

test('Live, Markdown and the lock, changed while writing, lose nothing: not the text, the place, nor Ctrl Z', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page);
	await page.keyboard.press('Control+End');
	let expected = NOTE;
	for (let i = 0; i < 8; i++) {
		await mode(page, i % 2 ? 'Live' : 'Markdown');
		await expect(page.locator('.cm-content')).toBeFocused();
		await page.keyboard.type(` **w${i}**`);
		expected += ` **w${i}**`;
		expect(await text(page)).toBe(expected);
		if (i % 3 === 2) {
			await page.getByRole('button', { name: 'Lock: read only' }).click();
			await page.keyboard.type('zzz');
			expect(await text(page)).toBe(expected);
			await page.getByRole('button', { name: 'Unlock to write' }).click();
			await expect(page.locator('.cm-content')).toBeFocused();
		}
	}
	for (let i = 0; i < 60 && (await text(page)) !== NOTE; i++) await page.keyboard.press('Control+z');
	expect(await text(page)).toBe(NOTE);
	expect(errors).toEqual([]);
});

test('written in two tabs one after the other, both have all of it, the cursor where it was', async ({ page, context }) => {
	const errors = watchErrors(page);
	await open(page, 'First line\n\nLast line');
	await page.waitForTimeout(1200);
	const other = await context.newPage();
	const otherErrors = watchErrors(other);
	await other.goto(page.url());
	await expect(other.locator('.cm-line').first()).toHaveText('First line');
	for (let i = 0; i < 4; i++) {
		await page.bringToFront();
		await page.locator('.cm-line').first().click();
		await page.keyboard.press('End');
		await page.keyboard.type(` a${i}`);
		await expect.poll(() => text(other), { timeout: 8000 }).toContain(` a${i}`);
		await other.bringToFront();
		await other.locator('.cm-line').last().click();
		await other.keyboard.press('End');
		await other.keyboard.type(` b${i}`);
		await expect.poll(() => text(page), { timeout: 8000 }).toContain(` b${i}`);
	}
	expect(await text(page)).toBe('First line a0 a1 a2 a3\n\nLast line b0 b1 b2 b3');
	expect(await text(other)).toBe(await text(page));
	expect([...errors, ...otherErrors]).toEqual([]);
});

test('written in two tabs in the same moment, no key of either is lost', async ({ page, context }) => {
	const errors = watchErrors(page);
	await open(page, 'First line\n\nIn the middle\n\nLast line');
	await page.waitForTimeout(1200);
	const other = await context.newPage();
	const otherErrors = watchErrors(other);
	await other.goto(page.url());
	await expect(other.locator('.cm-line').first()).toHaveText('First line');
	await other.locator('.cm-line').last().click();
	await other.keyboard.press('End');
	await page.locator('.cm-line').first().click();
	await page.keyboard.press('End');
	// each key goes in while the other tab's are on their way: neither waits for the other's save
	const here = ' written here, a word after the other, with no rest at all between them';
	const there = ' and written there, in the same seconds, in another place of the same note';
	for (let i = 0; i < 74; i++) {
		if (here[i]) await page.keyboard.type(here[i]);
		if (there[i]) await other.keyboard.type(there[i]);
		if (i % 9 === 0) await page.waitForTimeout(120);
	}
	const both = `First line${here}\n\nIn the middle\n\nLast line${there}`;
	await expect.poll(() => text(page), { timeout: 8000 }).toBe(both);
	await expect.poll(() => text(other), { timeout: 8000 }).toBe(both);
	// the cursor of each is where it was writing
	expect((await read(page)).head).toBe(`First line${here}`.length);
	expect((await read(other)).head).toBe(both.length);
	await page.reload();
	await expect(page.locator('.cm-line').first()).toHaveText(`First line${here}`);
	expect(await text(page)).toBe(both);
	expect([...errors, ...otherErrors]).toEqual([]);
});

test('a keyboard that composes (an accent, Japanese) writes what it composed, in formulas, lists and after "/"', async ({ page, browserName }) => {
	test.skip(browserName !== 'chromium', 'composing is asked of Chromium');
	const errors = watchErrors(page);
	await open(page, 'x');
	const cdp = await page.context().newCDPSession(page);
	const compose = async (steps: string[], end: string) => {
		for (const s of steps) await cdp.send('Input.imeSetComposition', { text: s, selectionStart: s.length, selectionEnd: s.length });
		await cdp.send('Input.insertText', { text: end });
	};
	await page.keyboard.press('End');
	await compose(['`', 'è'], 'è');
	await page.keyboard.type(' $');
	await compose(['´', 'é'], 'é');
	await page.keyboard.type('$ ');
	await compose(['に', 'にほ', 'にほん'], '日本');
	await page.keyboard.press('Enter');
	await page.keyboard.type('- **b');
	await compose(['~', 'ñ'], 'ñ');
	await page.keyboard.type('** /');
	await expect(page.locator('.cm-slash')).toBeVisible();
	await compose(['t', 'ta'], 'ta');
	await page.keyboard.press('Escape');
	expect(await text(page)).toBe('xè $é$ 日本\n- **bñ** /ta');
	expect(errors).toEqual([]);
});

test('keys as fast as they come, with a slow computer, are all there and in order', async ({ page, browserName }) => {
	const errors = watchErrors(page);
	await open(page, Array.from({ length: 30 }, () => NOTE).join('\n\n'));
	if (browserName === 'chromium') await (await page.context().newCDPSession(page)).send('Emulation.setCPUThrottlingRate', { rate: 6 });
	await page.keyboard.press('Control+Home');
	await page.keyboard.press('End');
	await page.keyboard.press('Enter');
	const words = 'the quick brown fox **jumps** over $x$ the lazy dog 0123456789 ';
	await page.keyboard.type(words.repeat(3), { delay: 0 });
	expect((await text(page)).split('\n')[1]).toBe(words.repeat(3));
	await page.waitForTimeout(2500);
	await page.reload();
	await expect(page.locator('.cm-content')).toBeVisible();
	expect((await text(page)).split('\n')[1].trimEnd()).toBe(words.repeat(3).trimEnd());
	expect(errors).toEqual([]);
});

test.describe('On a phone', () => {
	test.use({ viewport: { width: 412, height: 780 }, hasTouch: true });
	test('a tap writes where it is, "/" is in the screen, and the line written stays over the bar', async ({ page }) => {
		const errors = watchErrors(page);
		await open(page);
		const line = page.locator('.cm-line').filter({ hasText: /^The last words/ });
		await line.scrollIntoViewIfNeeded();
		await line.tap({ position: { x: 60, y: 12 } });
		await page.keyboard.press('End');
		await page.keyboard.press('Enter');
		await page.keyboard.type('/head');
		const list = page.locator('.cm-slash');
		await expect(list).toBeVisible();
		// for its first frame it is far over the screen: the editor measures it, then puts it in its place
		await expect.poll(async () => (await list.boundingBox())!.y).toBeGreaterThanOrEqual(0);
		const box = (await list.boundingBox())!;
		expect(box.x).toBeGreaterThanOrEqual(0);
		expect(box.x + box.width).toBeLessThanOrEqual(412);
		expect(box.y).toBeGreaterThanOrEqual(0);
		expect(box.y + box.height).toBeLessThanOrEqual(780);
		await list.getByRole('option', { name: 'Heading 2' }).tap();
		await page.keyboard.type('New part');
		expect((await text(page)).endsWith('\n## New part')).toBe(true);
		// the keyboard comes up: half of the page goes
		await page.setViewportSize({ width: 412, height: 430 });
		for (let i = 0; i < 12; i++) {
			await page.keyboard.press('Enter');
			await page.keyboard.type(`line ${i}`);
		}
		const bar = (await page.getByRole('toolbar', { name: 'Formatting' }).boundingBox())!;
		const now = await read(page);
		expect(now.bottom!).toBeLessThanOrEqual(bar.y + 1);
		expect(now.top!).toBeGreaterThanOrEqual(now.boxTop);
		expect(errors).toEqual([]);
	});
});

test('a click beside the text writes on that line, and is no shortcut of the app', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, 'First line\n\nSecond line');
	const box = (await page.locator('.cm-content').boundingBox())!;
	const second = (await page.locator('.cm-line').last().boundingBox())!;
	const y = second.y + second.height / 2;
	await page.mouse.click(box.x - 60, y);
	await expect(page.locator('.cm-content')).toBeFocused();
	expect((await read(page)).head).toBe('First line\n\n'.length);
	await page.keyboard.type('sn ');
	expect(await text(page)).toBe('First line\n\nsn Second line');
	await page.mouse.click(box.x + box.width + 40, y);
	await page.keyboard.type(' sn');
	expect(await text(page)).toBe('First line\n\nsn Second line sn');
	// a drag from the margin still selects
	await page.mouse.move(box.x + box.width - 5, y);
	await page.mouse.down();
	await page.mouse.move(box.x - 40, y, { steps: 6 });
	await page.mouse.up();
	const now = await read(page);
	expect(Math.abs(now.head - now.anchor)).toBeGreaterThan(5);
	// and a click there, words still selected, is a click as any other
	await page.mouse.click(box.x - 60, y);
	await expect(page.locator('.cm-content')).toBeFocused();
	expect((await read(page)).head).toBe((await read(page)).anchor);
	// locked, nothing to write in
	await page.getByRole('button', { name: 'Lock: read only' }).click();
	await page.mouse.click(box.x - 60, y);
	await expect(page.locator('.cm-content')).not.toBeFocused();
	expect(errors).toEqual([]);
});

test('a box ticked in Live is only ticked: the cursor stays where it was, and the line drawn', async ({ page }) => {
	await open(page, 'First line\n\n- [ ] one thing\n- [ ] another thing\n\nLast line');
	await page.keyboard.press('Control+Home');
	for (const name of ['one thing', 'another thing', 'one thing']) {
		const before = await read(page);
		const box = page.getByRole('checkbox', { name });
		const was = await box.getAttribute('aria-checked');
		await box.click();
		await expect(box).toHaveAttribute('aria-checked', was === 'true' ? 'false' : 'true');
		expect((await read(page)).head, name).toBe(before.head);
	}
	expect(await text(page)).toBe('First line\n\n- [ ] one thing\n- [x] another thing\n\nLast line');
});

test('a formula from "/" is one block from its first "$$", written on its background and drawn in its place', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, 'Before\n\n');
	await page.keyboard.type('/form');
	await expect(page.locator('.cm-slash')).toBeVisible();
	await page.keyboard.press('Enter');
	const fence = () =>
		page.locator('.cm-line').evaluateAll((lines) => lines.map((l) => [l.textContent, getComputedStyle(l).backgroundColor] as const));
	expect((await text(page)).trimEnd()).toBe('Before\n\n$$\n\n$$');
	const plain = (await fence())[0][1];
	// its three lines, the first "$$" too, have the background; what is around it hasn't
	const empty = await fence();
	expect(empty.slice(2, 5).map(([t]) => t)).toEqual(['$$', '', '$$']);
	for (const [t, colour] of empty.slice(2, 5)) expect(colour, `“${t}”`).not.toBe(plain);
	for (const [, colour] of empty.slice(5)) expect(colour).toBe(plain);
	await page.keyboard.type('x + y = 55');
	await page.waitForTimeout(400);
	// only its source while it is written
	await expect(page.locator('.katex-display')).toHaveCount(0);
	await page.keyboard.press('Control+Home');
	await expect(page.locator('.cm-live-math .katex-display')).toHaveCount(1);
	await expect(page.locator('.cm-line').filter({ hasText: '$$' })).toHaveCount(0);
	// a click on it: its source again
	await page.locator('.cm-live-math').click();
	await expect(page.locator('.cm-line').filter({ hasText: 'x + y = 55' })).toHaveCount(1);
	await expect(page.locator('.katex-display')).toHaveCount(0);
	expect(errors).toEqual([]);
});

test('clicks beside the text, one, two or three, slow or fast, always show the marks of that line', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, 'One **bold** a\n\nTwo **bold** b\n\nThree **bold** c');
	const box = (await page.locator('.cm-content').boundingBox())!;
	let k = 0;
	for (const clickCount of [1, 2, 3])
		for (const delay of [0, 5, 12, 60])
			for (const x of [box.x - 50, box.x + box.width + 30]) {
				const line = page.locator('.cm-line').nth([0, 2, 4][k++ % 3]);
				const at = (await line.boundingBox())!;
				await page.mouse.click(x, at.y + at.height / 2, { clickCount, delay });
				await expect.soft(line, `${clickCount} clicks, ${delay} ms`).toContainText('**bold**', { timeout: 1500 });
				await expect(page.locator('.cm-line').filter({ hasText: '**' })).toHaveCount(1);
			}
	expect(errors).toEqual([]);
});

for (const lines of [1, 60])
	test(`a page scrolled to its end stays still under new lines, written or pasted: ${lines} lines`, async ({ page }) => {
		const errors = watchErrors(page);
		await open(page, Array.from({ length: lines }, (_, i) => `Line **${i}**`).join('\n'));
		await page.keyboard.press('Control+End');
		await page.locator('.write').hover();
		await page.mouse.wheel(0, 20000);
		await page.waitForTimeout(400);
		const last = page.locator('.cm-line').filter({ hasText: `Line **${lines - 1}**` });
		const still = async (what: string) => {
			await page.waitForTimeout(250);
			expect.soft(Math.abs((await page.locator('.cm-line').filter({ hasText: new RegExp(`^Line (\\*\\*)?${lines - 1}\\b`) }).boundingBox())!.y - y), what).toBeLessThan(3);
		};
		const y = (await last.boundingBox())!.y;
		for (const k of [1, 2, 3]) {
			await page.keyboard.press('Enter');
			await page.keyboard.type(`more ${k}`);
			await still(`line ${k}`);
		}
		await page.locator('.cm-content').evaluate((el) => {
			const data = new DataTransfer();
			data.setData('text/plain', '\none\ntwo\nthree\nfour');
			el.dispatchEvent(new ClipboardEvent('paste', { clipboardData: data, bubbles: true, cancelable: true }));
		});
		await still('pasted');
		expect(errors).toEqual([]);
	});

test('the first change to a note moves nothing, "Edited just now" over it included', async ({ page }) => {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	const line = page.locator('.cm-line').first();
	await line.click();
	await page.waitForTimeout(500);
	const y = (await line.boundingBox())!.y;
	await page.keyboard.type('x');
	await expect(page.getByText('Edited just now')).toBeVisible();
	expect(Math.abs((await line.boundingBox())!.y - y)).toBeLessThan(1);
});

test('what is typed as soon as the text has the cursor again is all written, a space at the end of a line too', async ({ page }) => {
	const errors = watchErrors(page);
	const note = 'One **bold** a.\n\nLeft.';
	await open(page, note);
	for (const at of [15, note.length])
		for (let k = 0; k < 14; k++) {
			await page.evaluate((at) => {
				const view = (document.querySelector('.cm-content') as any).cmTile.root.view;
				view.dispatch({ selection: { anchor: at } });
				view.contentDOM.blur();
			}, at);
			await page.waitForTimeout(k % 2 ? 40 : 0);
			await page.keyboard.press('e');
			if (k % 3 === 1) await page.waitForTimeout(8);
			await page.keyboard.type(' xy');
			await expect.poll(() => text(page), { message: `at ${at}, ${k}`, timeout: 2000 }).toBe(`${note.slice(0, at)} xy${note.slice(at)}`);
			await page.evaluate((note) => {
				const view = (document.querySelector('.cm-content') as any).cmTile.root.view;
				view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: note } });
			}, note);
		}
	expect(errors).toEqual([]);
});
