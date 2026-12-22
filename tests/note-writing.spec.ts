import { expect, test, type Page } from '@playwright/test';
import { markdownMode, start } from './helpers';

/*
 * Writing a note as one does, looking for what goes wrong: whole texts typed a key at a time, each in Live and in
 * Markdown, read back as the editor has them; and keys at random, with the same ones each time (their seed is in the
 * test's name), after which the text is saved as it is shown, and Ctrl Z takes back all of it.
 */

// CodeMirror's own objects, read from its element
/* eslint-disable @typescript-eslint/no-explicit-any */
type EditorDom = HTMLElement & { cmTile?: { root?: { view?: { state: { doc: { toString(): string }; selection: { main: { head: number } } } } } } };
const text = (page: Page) => page.evaluate(() => (document.querySelector('.cm-content') as unknown as EditorDom).cmTile!.root!.view!.state.doc.toString());

function watchErrors(page: Page): string[] {
	const errors: string[] = [];
	page.on('pageerror', (e) => errors.push(e.message));
	// CodeMirror says on the console what an extension threw
	page.on('console', (m) => {
		if (m.type() === 'error' && !/Failed to load resource/.test(m.text())) errors.push(m.text());
	});
	return errors;
}

async function open(page: Page, markdown: boolean) {
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	if (markdown) await markdownMode(page);
	await page.locator('.cm-content').click();
}
async function clear(page: Page) {
	await page.locator('.cm-content').focus();
	await page.keyboard.press('Control+a');
	await page.keyboard.press('Delete');
	expect(await text(page)).toBe('');
}

/** What is typed ("\n" is Enter), and the text it makes when it isn't the same. */
const TEXTS: [name: string, typed: string, made?: string][] = [
	['words with accents and signs', 'Perché così? È già l’ora: “sì”, 50% & più… 🙂 [x] (y) {z} <b> #tag @nobody a_b_c 2*3*4 ~x = y'],
	['slashes that open no list', 'and/or 12/05/2026 1/2 km/h /usr/local/bin https://pallino.app/a/b?c=d#e // comment a / b'],
	['amounts', 'It costs $5 today.\nFrom $5 to $10, or $1,000.50.\nJust $7\nUS$ 8 and \\$9'],
	['formulas in a line', 'So $x^2$, $\\frac{a}{b}$ and ($\\alpha$). Then $$E = mc^2$$ there, $2 + 3$ and $2x$ too.'],
	['a formula’s block', 'Before\n\n$$\\sum_{i=0}^n i', 'Before\n\n$$\n\\sum_{i=0}^n i\n$$\n'],
	['"$" in code', '`echo $HOME` and `$x`\n```sh\necho $PATH /bin $1'],
	['bold and the others', '**bold** *it* _under_ ~~no~~ ==high== `code` [link](https://x.y) ![](z)'],
	['a list that goes on, and ends', '- one\ntwo\n\nout', '- one\n- two\nout'],
	['to-dos', '- [ ] one\ntwo /x\n\nout', '- [ ] one\n- [ ] two /x\nout'],
	['a numbered list', '1. one\ntwo\nthree $x$\n\nout', '1. one\n2. two\n3. three $x$\nout'],
	['a quote', '> one $5\ntwo', '> one $5\n> two'],
	['headings', '# One\n## Two $x$\ntext\n### Three\n---\ntext'],
	['a table', '| a | b |\n| --- | --- |\n| $x$ | 1/2 |'],
	['empty lines', 'a\n\n\nb\n\nc']
];

for (const markdown of [false, true]) {
	test(`what is typed is what is written: ${markdown ? 'Markdown' : 'Live'}`, async ({ page }) => {
		const errors = watchErrors(page);
		await open(page, markdown);
		for (const [name, typed, made = typed] of TEXTS) {
			await clear(page);
			await page.keyboard.type(typed);
			expect.soft(await text(page), name).toBe(made);
			// Esc if a list is open; what is typed goes back by Ctrl Z, and comes again
			await page.keyboard.press('Control+z');
			await page.keyboard.press('Control+y');
			expect.soft(await text(page), `${name}, undone and done again`).toBe(made);
		}
		expect(errors).toEqual([]);
	});
}

test('each block of "/", on an empty line, on words and in a list, is one step for Ctrl Z', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, false);
	await page.keyboard.press('Control+a');
	await page.keyboard.type('/');
	await expect(page.locator('.cm-slash .cm-completionLabel').first()).toBeVisible();
	const names = await page.locator('.cm-slash .cm-completionLabel').allTextContents();
	await page.keyboard.press('Escape');
	const blocks = names.filter((n) => !['Picture', 'New task', 'Attach task'].includes(n));
	expect(blocks.length).toBeGreaterThan(12);
	for (const before of ['', 'Some words ', '- item ', '- [ ] ', '> quoted ', '# Title ', 'First\nSecond ']) {
		for (const name of blocks) {
			await clear(page);
			await page.keyboard.type(`${before}/${name.toLowerCase()}`);
			const typed = await text(page);
			const list = page.locator('.cm-slash');
			await expect(list, `${name} after "${before}"`).toBeVisible();
			await page.keyboard.press('Enter');
			await expect(list).toHaveCount(0);
			const made = await text(page);
			expect.soft(made, `${name} after "${before}"`).not.toContain(`/${name.toLowerCase()}`);
			for (const word of before.match(/[A-Za-z]{2,}/g) ?? []) expect.soft(made, `${name} after "${before}" keeps its words`).toContain(word);
			await page.keyboard.press('Control+z');
			expect.soft(await text(page), `${name} after "${before}", undone`).toBe(typed);
		}
	}
	expect(errors).toEqual([]);
});

/**
 * In Live the line the cursor is on is shown as it is written, its marks too: what it shows and what it is, when they
 * differ. A callout's lines and what is drawn whole (a picture, a table gone over) have their own ways.
 */
const asleep = (page: Page) =>
	page.evaluate(() => {
		const el = document.querySelector('.cm-content') as HTMLElement & { cmTile: { root: { view: any } } };
		const view = el.cmTile.root.view;
		const sel = view.state.selection.main;
		if (!view.hasFocus || !sel.empty || view.state.doc.length === 0) return null;
		const line = view.state.doc.lineAt(sel.head);
		const at = view.domAtPos(line.from).node;
		const dom = (at.nodeType === 1 ? (at as Element) : at.parentElement!).closest('.cm-line');
		if (!dom || dom.className.includes('callout') || /^\s*(>|!\[|\|)/.test(line.text)) return null;
		const shown = dom.textContent!.replace(/\u200b/g, '');
		// a list's mark and a box are drawn in their place
		const words = (t: string) => t.replace(/^\s*(?:[-*+]|\d+[.)])\s+(?:\[[ xX]\]\s?)?/, '').trim();
		return words(shown) === words(line.text) || words(line.text).endsWith(shown.trim()) ? null : { shown, is: line.text };
	});

/** Numbers that look like chance, the same for the same [seed]. */
function chance(seed: number) {
	return (n: number) => {
		seed = (seed + 0x6d2b79f5) | 0;
		let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
		t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
		return ((t ^ (t >>> 14)) >>> 0) % n;
	};
}

const PIECES = ['word', ' ', ' ', 'è', '$', '$$', '$x$', '$5 ', '/', '/h', ' /tab', '**', '*', '_', '`', '```', '- ', '- [ ] ', '1. ', '> ', '> [!NOTE]', '# ', '| a | b |', '---', '\\', '(', '[', '==', 'https://a.b/c'];
const KEYS = ['Enter', 'Enter', 'Enter', 'Backspace', 'Backspace', 'Delete', 'Tab', 'Shift+Tab', 'ArrowLeft', 'ArrowRight', 'ArrowUp', 'ArrowDown', 'Home', 'End', 'Escape', 'Shift+ArrowLeft', 'Shift+ArrowUp', 'Control+b', 'Control+i', 'Control+z', 'Control+y', 'Control+Home', 'Control+End', 'Control+Backspace'];

for (const seed of [1, 2, 3, 4, 5, 6]) {
	const markdown = seed % 3 === 0;
	test(`keys at random, ${markdown ? 'Markdown' : 'Live'}, seed ${seed}`, async ({ page, browserName }) => {
		test.skip(browserName !== 'chromium' && !!process.env.CI, 'long: in CI, chance is asked of Chromium alone');
		const errors = watchErrors(page);
		await open(page, markdown);
		await clear(page);
		const pick = chance(seed);
		const done: string[] = [];
		for (let i = 0; i < 350; i++) {
			const piece = pick(5) < 3;
			const what = piece ? PIECES[pick(PIECES.length)] : KEYS[pick(KEYS.length)];
			done.push(what);
			if (piece) await page.keyboard.type(what);
			else {
				// Enter on "/" picks a block, but a picture, a task or a date would leave the text: those are tested apart
				if ((what === 'Enter' || what === 'Tab') && (await page.locator('.cm-slash [aria-selected]').filter({ hasText: /Picture|task/ }).count()) > 0) await page.keyboard.press('Escape');
				await page.keyboard.press(what);
			}
			if (errors.length > 0) break;
			// Esc out of the text, a table's panel: back to writing
			if (!(await page.evaluate(() => !!document.activeElement?.closest('.cm-content')))) {
				if (await page.locator('dialog[open]').count()) await page.keyboard.press('Escape');
				await page.locator('.cm-content').focus();
			}
			if (!markdown && i % 5 === 0) await expect.poll(() => asleep(page), { message: done.slice(-6).join(' · '), timeout: 2000 }).toBeNull();
		}
		expect(errors, `after ${done.slice(-12).join(' · ')}`).toEqual([]);
		const shown = await text(page);
		// saved as it is shown
		await page.waitForTimeout(1500);
		await page.reload();
		await expect(page.locator('.cm-content')).toBeVisible();
		expect((await text(page)).trimEnd()).toBe(shown.trimEnd());
		expect(errors).toEqual([]);
	});

	test(`all of it goes by Ctrl Z and comes back by Ctrl Y, seed ${seed}`, async ({ page, browserName }) => {
		test.skip(browserName !== 'chromium' && !!process.env.CI, 'long: in CI, chance is asked of Chromium alone');
		await open(page, markdown);
		await clear(page);
		const pick = chance(seed * 1000);
		for (let i = 0; i < 120; i++) await page.keyboard.type(PIECES[pick(PIECES.length)] + (pick(4) === 0 ? '\n' : ''));
		await page.keyboard.press('Escape');
		await page.locator('.cm-content').focus();
		const written = await text(page);
		let last = '';
		for (let i = 0; i < 400 && last !== (last = await text(page)); i++) await page.keyboard.press('Control+z');
		expect(await text(page)).toContain('passport');
		last = '';
		for (let i = 0; i < 400 && last !== (last = await text(page)); i++) await page.keyboard.press('Control+y');
		expect(await text(page)).toBe(written);
	});
}

/** Where the text can be clicked: in the scroller, over what floats at its foot. */
async function area(page: Page) {
	const box = (await page.locator('.write').boundingBox())!;
	const content = (await page.locator('.cm-content').boundingBox())!;
	return { left: content.x, right: content.x + content.width, top: box.y + 4, bottom: box.y + box.height - 110 };
}

const MOUSE_NOTE = '# Title\n\nSome words with $x^2$, **bold** and `code` to click on.\n\n- one\n- two\n  - under\n- three\n\n- [ ] to do\n- [x] done\n\n> [!TIP] A callout\n> its words\n\n$$\n\\frac{a}{b}\n$$\n\n| a | b |\n| --- | --- |\n| 1 | 2 |\n\n```js\nlet a = 1;\n```\n\n1. first\n2. second\n\n## Part\n\nThe last words.';

// MOUSE_SEEDS=21,22… looks further
for (const seed of (process.env.MOUSE_SEEDS ?? '11,12,13,14,15,16').split(',').map(Number)) {
	const markdown = seed % 3 === 0;
	test(`the mouse and the keys at random, ${markdown ? 'Markdown' : 'Live'}, seed ${seed}`, async ({ page, browserName }) => {
		test.skip(browserName !== 'chromium' && !!process.env.CI, 'long: in CI, chance is asked of Chromium alone');
		const errors = watchErrors(page);
		await open(page, markdown);
		await clear(page);
		await page.locator('.cm-content').evaluate((el, words) => {
			const view = (el as any).cmTile.root.view;
			view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: words }, selection: { anchor: words.length }, userEvent: 'input.paste' });
		}, MOUSE_NOTE);
		// a table's or a list's panel, loaded the first time, may come over what is about to be clicked
		await page.addLocatorHandler(page.locator('dialog[open]').first(), () => page.keyboard.press('Escape'));
		expect(await text(page)).toBe(MOUSE_NOTE);
		const pick = chance(seed);
		const done: string[] = [];
		const box = await area(page);
		const point = () => ({ x: box.left - 30 + pick(Math.round(box.right - box.left + 60)), y: box.top + pick(Math.round(box.bottom - box.top)) });
		const bar = page.getByRole('toolbar', { name: 'Formatting' });
		for (let i = 0; i < 130 && errors.length === 0; i++) {
			// a panel that was still loading as the step before ended
			for (let k = 0; k < 3 && (await page.locator('dialog[open]').count()); k++) {
				await page.keyboard.press('Escape');
				await page.waitForTimeout(120);
			}
			const a = point();
			const b = point();
			const does = pick(12);
			done.push(`${does} ${a.x | 0},${a.y | 0}`);
			if (does < 3) {
				await page.mouse.click(a.x, a.y);
				await page.keyboard.type(PIECES[pick(PIECES.length)]);
			} else if (does === 3) await page.mouse.dblclick(a.x, a.y);
			else if (does === 4) await page.mouse.click(a.x, a.y, { clickCount: 3 });
			else if (does === 5 || does === 6) {
				// words selected, or a paragraph moved by its handle, left of the text
				await page.mouse.move(a.x, a.y);
				await page.mouse.down();
				await page.mouse.move((a.x + b.x) / 2, (a.y + b.y) / 2, { steps: 3 });
				await page.mouse.move(b.x, b.y, { steps: 3 });
				await page.mouse.up();
				if (pick(3) === 0) await page.keyboard.type(['*', '$', '`', 'x'][pick(4)]);
			} else if (does === 7) {
				await page.mouse.click(a.x, a.y, { button: 'right' });
				const items = page.getByRole('menu', { name: 'Format text' }).getByRole('button').or(page.getByRole('menu', { name: 'Format text' }).getByRole('menuitem'));
				const n = await items.count();
				if (n > 0 && pick(2) === 0) await items.nth(pick(Math.min(6, n))).click();
			} else if (does === 8) {
				await page.mouse.move(a.x, a.y);
				await page.mouse.wheel(0, pick(900) - 450);
			} else if (does === 9) await bar.getByRole('button', { name: pick(2) ? 'Bold' : 'Italic', exact: true }).click();
			else if (does === 10) {
				await page.mouse.click(a.x, a.y);
				await page.keyboard.type(' /');
				// a list on its way out (another "/", just left) is gone by then
				await page.waitForTimeout(120);
				const options = page.locator('.cm-slash [role=option]');
				if (await options.count()) {
					const before = await text(page);
					await options.nth(pick(6)).click({ timeout: 3000 }).catch(async (e) => {
						throw new Error(`${done.slice(-3).join(' · ')}: the list went\n${JSON.stringify(before)}\n${JSON.stringify(await text(page))}\n${e}`);
					});
				}
			} else {
				const key = KEYS[pick(KEYS.length)];
				done.push(key);
				await page.keyboard.press(key);
			}
			// a table's or a list's panel, the text's menu: closed again
			for (let k = 0; k < 3 && (await page.locator('dialog[open], [role=menu]').count()); k++) {
				await page.keyboard.press('Escape');
				// closed by then: another Esc would be the note's, and leave it
				await page.waitForTimeout(120);
			}
			// out of the text: back to writing, or the next Esc would leave the note
			expect(page.url(), done.slice(-4).join(' · ')).toContain('/note/');
			if (!(await page.evaluate(() => !!document.activeElement?.closest('.cm-content')))) await page.locator('.cm-content').focus({ timeout: 4000 }).catch((e) => {
				throw new Error(`the note went: ${done.slice(-8).join(' · ')}\n${page.url()}\n${e}`);
			});
			if (!markdown) await expect.poll(() => asleep(page), { message: done.slice(-6).join(' · '), timeout: 2000 }).toBeNull();
			// a link clicked, a page left: the note stays
			expect(page.url(), done.slice(-4).join(' · ')).toContain('/note/');
		}
		expect(errors, `after ${done.slice(-8).join(' · ')}`).toEqual([]);
		const shown = await text(page);
		await page.waitForTimeout(1500);
		await page.reload();
		await expect(page.locator('.cm-content')).toBeVisible();
		expect((await text(page)).trimEnd()).toBe(shown.trimEnd());
		expect(errors).toEqual([]);
	});
}

test('a click puts the cursor where it is, also past a line’s end and in the room under the note', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, false);
	await clear(page);
	await page.keyboard.type('First line\nSecond $x$ line\nThe last');
	const at = page.locator('.cm-line');
	const box = async (i: number) => (await at.nth(i).boundingBox())!;
	const first = await box(0);
	await page.mouse.click(first.x + first.width - 5, first.y + first.height / 2);
	await page.keyboard.type('!');
	expect(await text(page)).toBe('First line!\nSecond $x$ line\nThe last');
	const last = await box(2);
	await page.mouse.click(last.x + 200, last.y + last.height + 160);
	await page.keyboard.type('.');
	expect(await text(page)).toBe('First line!\nSecond $x$ line\nThe last.');
	// a list of "/" goes with a click elsewhere, the "/" stays
	await page.keyboard.type(' /');
	await expect(page.locator('.cm-slash')).toBeVisible();
	await page.mouse.click(first.x + 2, first.y + first.height / 2);
	await expect(page.locator('.cm-slash')).toHaveCount(0);
	expect(await text(page)).toBe('First line!\nSecond $x$ line\nThe last. /');
	// words picked by a double click, put in a formula
	await page.mouse.dblclick(first.x + 10, first.y + first.height / 2);
	await page.keyboard.type('$');
	expect(await text(page)).toBe('$First$ line!\nSecond $x$ line\nThe last. /');
	expect(errors).toEqual([]);
});

test('Live shows the marks of the paragraph written or selected, whatever the mouse did before', async ({ page }) => {
	const errors = watchErrors(page);
	await open(page, false);
	await clear(page);
	await page.keyboard.type('One **bold** word\n\nTwo *leaning* words\n\nThree ==marked== words');
	const line = (i: number) => page.locator('.cm-line').nth(i);
	const shown = async (one: string, two: string, three: string) => {
		await expect.soft(line(0)).toHaveText(one);
		await expect.soft(line(2)).toHaveText(two);
		await expect.soft(line(4)).toHaveText(three);
	};
	await shown('One bold word', 'Two leaning words', 'Three ==marked== words');
	const box = async (i: number) => {
		const b = (await line(i).boundingBox())!;
		return { x: b.x, y: b.y + b.height / 2 };
	};
	// words selected with a drag, in another paragraph
	const one = await box(0);
	await page.mouse.move(one.x + 2, one.y);
	await page.mouse.down();
	await page.mouse.move(one.x + 60, one.y, { steps: 5 });
	await shown('One bold word', 'Two leaning words', 'Three ==marked== words');
	await page.mouse.up();
	await shown('One **bold** word', 'Two leaning words', 'Three marked words');
	// the whole of one
	const two = await box(2);
	await page.mouse.click(two.x + 20, two.y, { clickCount: 3 });
	await shown('One bold word', 'Two *leaning* words', 'Three marked words');
	// words dragged to another place: the browser says no "mouseup" then
	const three = await box(4);
	await page.mouse.dblclick(three.x + 15, three.y);
	await page.mouse.move(three.x + 15, three.y);
	await page.mouse.down();
	await page.mouse.move(three.x + 40, three.y - 10, { steps: 4 });
	const end = await box(2);
	await page.mouse.move(end.x + 2, end.y, { steps: 6 });
	await page.mouse.up();
	expect(await text(page)).toContain('Three');
	await page.keyboard.press('Control+Home');
	await expect.soft(line(0)).toHaveText('One **bold** word');
	await page.keyboard.press('Control+End');
	await expect(line(0)).toHaveText('One bold word');
	await expect(line(4)).toContainText('==marked==');
	// from Markdown to Live, writing
	await markdownMode(page);
	await page.getByRole('button', { name: 'More', exact: true }).click();
	await page.getByRole('menuitemradio', { name: /^Live/ }).click();
	await expect(page.locator('.cm-content')).toBeFocused();
	await expect(line(0)).toHaveText('One bold word');
	await expect(line(4)).toContainText('==marked==');
	expect(errors).toEqual([]);
});
