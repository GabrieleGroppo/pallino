import { expect, test, type Page } from '@playwright/test';
import { lockNote, noteText, openAdd, openNewNote, setNote, start, unlockNote } from './helpers';


/** The note's lines as they are written, its marks too. */
const lines = async (page: Page) => (await noteText(page)).split('\n');

async function dragText(page: Page, from: string, to: string, after = true, cancel = false) {
	const shown = page.locator('.cm-line');
	await shown.filter({ hasText: from }).first().hover();
	const grip = page.getByRole('button', { name: 'Move text', exact: true });
	await expect(grip).toBeVisible();
	await grip.hover();
	const target = (await shown.filter({ hasText: to }).first().boundingBox())!;
	await page.mouse.down();
	await page.mouse.move(target.x + 40, target.y + target.height * (after ? 0.8 : 0.2), { steps: 6 });
	await expect(page.locator('.cm-moveLine')).toBeVisible();
	if (cancel) await page.keyboard.press('Escape');
	await page.mouse.up();
	await expect(page.locator('.cm-movePreview')).toBeHidden();
}

test('the text handle moves paragraphs, with cancel, undo and persistence', async ({ page }) => {
	await openNewNote(page, 'Alpha\n\nBravo\n\nCharlie');
	const shown = page.locator('.cm-line');
	const original = ['Field notes', '', 'Alpha', '', 'Bravo', '', 'Charlie'];
	const moved = ['Field notes', '', 'Bravo', '', 'Charlie', '', 'Alpha'];
	await expect(shown).toHaveText(original);
	await dragText(page, 'Alpha', 'Charlie', true, true);
	await expect(shown).toHaveText(original);
	await dragText(page, 'Alpha', 'Charlie');
	await expect(shown).toHaveText(moved);
	await page.keyboard.press('Control+z');
	await expect(shown).toHaveText(original);
	await page.keyboard.press('Control+Shift+z');
	await expect(shown).toHaveText(moved);
	await dragText(page, 'Alpha', 'Bravo', false);
	await expect(shown).toHaveText(original);
	await dragText(page, 'Bravo', 'Charlie');
	await lockNote(page);
	await page.reload();
	await expect(shown).toHaveText(['Field notes', '', 'Alpha', '', 'Charlie', '', 'Bravo']);
});

test('the text handle stays by its block when the text above changes height under the pointer', async ({ page }) => {
	await openNewNote(page, 'Alpha\n\nBravo\n\nCharlie');
	const line = page.locator('.cm-line').filter({ hasText: 'Bravo' });
	const handle = page.locator('.cm-moveHandle');
	await line.hover();
	await handle.hover();
	// as a picture or a font that has just come would do
	await page.addStyleTag({ content: '.cm-line:first-child { padding-bottom: 14px !important; }' });
	await page.locator('.cm-content').evaluate((el) => (el as unknown as { cmTile: { root: { view: { requestMeasure(): void } } } }).cmTile.root.view.requestMeasure());
	await expect.poll(async () => {
		const [box, at] = [(await handle.boundingBox())!, (await line.boundingBox())!];
		return Math.round(box.y + box.height / 2 - at.y - at.height / 2);
	}).toBe(0);
	await expect(handle).toBeVisible();
	const target = (await page.locator('.cm-line').filter({ hasText: 'Charlie' }).boundingBox())!;
	await page.mouse.down();
	await page.mouse.move(target.x + 40, target.y + target.height * 0.8, { steps: 6 });
	await expect(page.locator('.cm-moveLine')).toBeVisible();
	await page.mouse.up();
	await expect(page.locator('.cm-line')).toHaveText(['Field notes', '', 'Alpha', '', 'Charlie', '', 'Bravo']);
});

test('the text handle moves numbered items with their children and respects a multiline selection', async ({ page }) => {
	await openNewNote(page, '4. Alpha\n   - Child\n5. Bravo\n6. Charlie\n\nDelta\nEcho\nFox');
	await dragText(page, 'Charlie', 'Alpha', false);
	expect(await lines(page)).toEqual(['Field notes', '', '4. Charlie', '5. Alpha', '   - Child', '6. Bravo', '', 'Delta', 'Echo', 'Fox']);
	await dragText(page, 'Child', 'Bravo');
	expect(await lines(page)).toEqual(['Field notes', '', '4. Charlie', '5. Bravo', '6. Alpha', '   - Child', '', 'Delta', 'Echo', 'Fox']);
	await page.locator('.cm-line').filter({ hasText: 'Delta' }).click();
	await page.keyboard.press('Home');
	await page.keyboard.press('Shift+ArrowDown');
	await page.keyboard.press('Shift+End');
	await dragText(page, 'Delta', 'Fox');
	expect(await lines(page)).toEqual(['Field notes', '', '4. Charlie', '5. Bravo', '6. Alpha', '   - Child', '', 'Fox', 'Delta', 'Echo']);
});

test('the text handle keeps code intact, and moves a line of a table, that is text', async ({ page }) => {
	const table = ['| A | B |', '| --- | --- |', '| One | Two |'];
	const code = ['~~~js', 'const sample = 2;', '~~~'];
	await openNewNote(page, [...table, '', ...code, '', 'End'].join('\n'));
	await dragText(page, 'const sample', 'End');
	expect(await lines(page)).toEqual(['Field notes', '', ...table, '', 'End', '', ...code]);
	await dragText(page, 'One', 'End');
	// the empty lines stay where they are, as for any other line
	expect(await lines(page)).toEqual(['Field notes', '', '| A | B |', '| --- | --- |', 'End', '', '| One | Two |', '', ...code]);
});

test('the text handle is absent on phones and locked notes, including on resize', async ({ page }) => {
	await openNewNote(page, 'Alpha\nBravo');
	const line = page.locator('.cm-line').filter({ hasText: 'Alpha' });
	const handle = page.locator('.cm-moveHandle');
	await line.hover();
	await expect(handle).toBeVisible();
	await page.setViewportSize({ width: 390, height: 844 });
	await line.hover();
	await expect(handle).toHaveCount(0);
	await page.setViewportSize({ width: 1200, height: 860 });
	await line.hover();
	await expect(handle).toBeVisible();
	await lockNote(page);
	await line.hover();
	await expect(handle).toHaveCount(0);
});

test('a quote is edited at the word clicked without moving, and a callout\'s first line is words of it', async ({ page }) => {
	await openNewNote(page, '> [!TIP] Supplies\n> First line\n>\n> Green apples\n\nAfter');
	const quote = page.locator('.cm-live-quoted');
	await page.getByText('After', { exact: true }).click();
	await expect(quote).toHaveText(['[!TIP] Supplies', 'First line', '', 'Green apples']);
	const body = quote.last();
	const before = (await body.boundingBox())!;
	const place = await body.evaluate((el) => {
		const walk = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
		let text = walk.nextNode()!;
		while (!text.textContent!.includes('Green')) text = walk.nextNode()!;
		const range = document.createRange();
		range.setStart(text, text.textContent!.indexOf('Green') + 6);
		range.collapse(true);
		const { x, y, height } = range.getBoundingClientRect();
		return { x, y: y + height / 2 };
	});
	await page.mouse.click(place.x, place.y);
	await page.keyboard.type('fresh ');
	await expect(body).toContainText('Green fresh apples');
	expect((await body.boundingBox())!.y).toBeCloseTo(before.y);
	await page.keyboard.press('End');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Tea');
	await page.keyboard.press('Home');
	await page.keyboard.press('Backspace');
	await page.keyboard.press('Control+z');
	await lockNote(page);
	await page.reload();
	await expect(quote).toHaveText(['[!TIP] Supplies', 'First line', '', 'Green fresh apples', 'Tea']);
	expect(await lines(page)).toEqual(['Field notes', '', '> [!TIP] Supplies', '> First line', '>', '> Green fresh apples', '> Tea', '', 'After']);
});

test('locking a note keeps its undo history and the search panel follows the lock', async ({ page }) => {
	await openNewNote(page, 'Before');
	const editor = page.locator('.cm-content');
	await editor.click();
	await page.keyboard.press('Control+End');
	await page.keyboard.insertText(' 🚀 after');
	await page.keyboard.press('Control+f');
	const replace = page.locator('.cm-search button[name=replaceAll]');
	await expect(replace).toBeVisible();
	await lockNote(page);
	await page.keyboard.press('Control+f');
	const search = page.locator('.cm-search input').first();
	await expect(search).toBeFocused();
	await expect(replace).toHaveCount(0);
	await search.pressSequentially('after');
	await search.press('Enter');
	await expect(editor).toContainText('Before 🚀 after');
	await search.press('Escape');
	await unlockNote(page);
	await expect(editor).toBeFocused();
	await page.keyboard.press('Control+z');
	await expect(editor).not.toContainText('after');
	await page.keyboard.press('Control+Shift+z');
	await expect(editor).toContainText('Before 🚀 after');
	await lockNote(page);
	await page.reload();
	await expect(page.locator('.cm-content')).toContainText('Before 🚀 after');
});

test('a drag over a checkbox leaves it alone, a click changes just that item, including after reload', async ({ page }) => {
	await openNewNote(page, '- [ ] Apples\n- [ ] Bread\n- [x] Tea');
	await lockNote(page);
	const boxes = page.locator('.cm-live-box');
	await expect(boxes).toHaveCount(3);
	const bounds = (await boxes.first().boundingBox())!;
	await page.mouse.move(bounds.x + bounds.width / 2, bounds.y + bounds.height / 2);
	await page.mouse.down();
	await page.mouse.move(bounds.x + 120, bounds.y + 20, { steps: 6 });
	await page.mouse.up();
	await expect(boxes.first()).toHaveAttribute('aria-checked', 'false');
	await boxes.nth(1).click();
	await expect(boxes.nth(1)).toHaveAttribute('aria-checked', 'true');
	await page.reload();
	await expect(boxes.nth(1)).toHaveAttribute('aria-checked', 'true');
	expect(await lines(page)).toEqual(['Field notes', '', '- [ ] Apples', '- [x] Bread', '- [x] Tea']);
});

test('code samples stay literal when read, unlocked, and read again', async ({ page }) => {
	const errors: Error[] = [];
	page.on('pageerror', (e) => errors.push(e));
	const sample = ['> [!NOTE] A sample', '> Just code', '![Sample](img/sample.webp)', '- [ ] Example'];
	await openNewNote(page, ['~~~md', ...sample, '~~~', '', '> Actual quote', '> Words'].join('\n'));
	for (let i = 0; i < 3; i++) {
		await lockNote(page);
		await expect(page.locator('.cm-live-quoted')).toHaveText(['Actual quote', 'Words']);
		await expect(page.locator('.cm-live-code-body')).toHaveText(sample);
		await expect(page.locator('.cm-live-box')).toHaveCount(0);
		await unlockNote(page);
	}
	expect(errors).toEqual([]);
});

test('searching past the viewport while locked and unlocking keeps the match in sight', async ({ page }) => {
	const body = Array.from({ length: 950 }, (_, i) => 'Observation ' + i).join('\n');
	await openNewNote(page, body);
	await lockNote(page);
	await page.keyboard.press('Control+f');
	const find = page.locator('.cm-search input').first();
	await find.pressSequentially('Observation 912');
	await find.press('Enter');
	const match = page.locator('.cm-line').filter({ hasText: 'Observation 912' });
	await expect(match).toBeInViewport();
	await find.press('Escape');
	await unlockNote(page);
	await expect(match).toBeInViewport();
	await page.keyboard.press('End');
	await page.keyboard.insertText(' confirmed');
	await lockNote(page);
	await expect(match).toContainText('confirmed');
	await page.reload();
	await expect(page.locator('.cm-line').filter({ hasText: 'Observation 912 confirmed' })).toBeInViewport();
});

test('lists have no inline buttons and their options are in the editor menu', async ({ page }) => {
	await openNewNote(page, '- Apples\n- Pears\n\n1. First\n2. Second\n\n- [ ] Bread\n- [x] Tea');
	await expect(page.locator('.cm-live-list-at')).toHaveCount(0);
	const pears = page.locator('.cm-line', { hasText: 'Pears' });
	await pears.click();
	await page.keyboard.press('End');
	await page.keyboard.press('ArrowLeft');
	await page.keyboard.press('Shift+F10');
	await page.getByRole('menuitem', { name: 'Order the list' }).click();
	const panel = page.getByRole('dialog', { name: 'List' });
	await expect(panel.getByRole('listitem')).toHaveText([/Apples/, /Pears/]);
	await panel.getByRole('button', { name: 'Done' }).click();
	await lockNote(page);
	const bread = page.getByRole('checkbox', { name: 'Bread' });
	await bread.click();
	await expect(bread).toBeChecked();
	await unlockNote(page);
	await expect(page.locator('.cm-live-list-at')).toHaveCount(0);
});

test('a checklist far down a long note keeps its offsets and checked-to-bottom order', async ({ page }) => {
	const prefix = Array.from({ length: 330 }, (_, i) => 'Section ' + i + '\n\n- [ ] Keep this line\n- [x] Already done\n').join('\n');
	await openNewNote(page, prefix + '\n- [ ] Blue\n- [ ] Green\n- [ ] Red');
	await lockNote(page);
	const scroller = page.locator('.note-page [data-scroller]');
	await scroller.evaluate((el) => (el.scrollTop = el.scrollHeight));
	await expect(scroller.getByRole('checkbox', { name: 'Blue' })).toBeVisible();
	await expect(scroller.locator('.cm-live-list')).toHaveCount(0);
	await unlockNote(page);
	await page.locator('.cm-line', { hasText: 'Green' }).click();
	await page.getByRole('button', { name: 'Lists', exact: true }).click();
	await page.getByRole('menuitemcheckbox', { name: 'Order the list' }).click();
	const list = page.getByRole('dialog', { name: 'List' });
	await list.getByRole('switch', { name: 'Checked to the bottom' }).click();
	await list.getByRole('button', { name: 'Done' }).click();
	await lockNote(page);
	await scroller.getByRole('checkbox', { name: 'Blue' }).click();
	await expect(scroller.getByRole('checkbox', { name: 'Blue' })).toBeChecked();
	await page.reload();
	await expect(scroller.getByRole('checkbox', { name: 'Blue' })).toBeChecked();
	await expect(scroller.locator('.cm-live-list')).toHaveCount(0);
	const text = await lines(page);
	expect(text.at(-1)).toBe('- [x] Blue');
	expect(text).toContain('- [ ] Green');
});

test('a line that has nowhere to move to leaves the page where it is', async ({ page }) => {
	await openNewNote(page, 'One\nTwo');
	// room to scroll on both sides
	await page.setViewportSize({ width: 1000, height: 200 });
	const top = () => page.locator('[data-scroller]').evaluate((e) => e.scrollTop);
	for (const [line, key] of [['Two', 'Alt+ArrowDown'], ['Field notes', 'Alt+ArrowUp']] as const) {
		await page.locator('.cm-line').filter({ hasText: line }).last().click();
		await page.locator('[data-scroller]').evaluate((e) => (e.scrollTop = 30));
		const before = await top();
		expect(before).toBeGreaterThan(0);
		await page.keyboard.press(key);
		// the browser's own scroll goes on for a while
		await page.waitForTimeout(400);
		expect(await top(), key).toBe(before);
	}
	expect(await lines(page)).toEqual(['Field notes', '', 'One', 'Two']);
});

test('pasting an item renumbers the list in one undo step', async ({ page }) => {
	await openNewNote(page, '4. First\n5. Last');
	await page.locator('.cm-line').last().click();
	await page.keyboard.press('Home');
	await page.locator('.cm-content').evaluate((el) => {
		const clipboardData = new DataTransfer();
		clipboardData.setData('text/plain', '9. New\n');
		const paste = new ClipboardEvent('paste', { bubbles: true, cancelable: true });
		Object.defineProperty(paste, 'clipboardData', { value: clipboardData });
		el.dispatchEvent(paste);
	});
	expect(await lines(page)).toEqual(['Field notes', '', '4. First', '5. New', '6. Last']);
	await page.keyboard.press('Control+z');
	expect(await lines(page)).toEqual(['Field notes', '', '4. First', '5. Last']);
});

test('in Add a quote keeps text, including a multiline paste replacing a selection', async ({ page }) => {
	await start(page, false);
	const add = await openAdd(page);
	await add.getByRole('radio', { name: 'Note' }).click();
	const text = add.getByRole('textbox', { name: 'Note text' });
	await text.fill('Field notes');
	await page.keyboard.press('Control+End');
	await page.keyboard.press('Enter');
	await add.getByRole('button', { name: 'More formatting' }).click();
	await add.getByRole('menuitemcheckbox', { name: /^Quote/ }).click();
	await expect(text).toBeFocused();
	await page.keyboard.type('Keep old');
	await page.keyboard.press('Control+Shift+ArrowLeft');
	await text.evaluate((el) => {
		const clipboardData = new DataTransfer();
		clipboardData.setData('text/plain', 'this\nnext\nlast');
		const paste = new ClipboardEvent('paste', { bubbles: true, cancelable: true });
		// Firefox supplies an empty DataTransfer for synthetic clipboard events.
		Object.defineProperty(paste, 'clipboardData', { value: clipboardData });
		el.dispatchEvent(paste);
	});
	await expect(add.locator('.cm-live-quoted')).toHaveCount(3);
	await page.keyboard.press('Control+z');
	await expect(add.locator('.cm-live-quoted')).toHaveCount(1);
	await page.keyboard.press('Control+Shift+z');
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: 'Field notes' })).toBeVisible();
	expect(await lines(page)).toEqual(['Field notes', '> Keep this', '> next', '> last']);
});

test('right click makes bold a backward selection in a quote and keeps its prefix', async ({ page }) => {
	await openNewNote(page, '> Supplies\n> Green apples\n\nAfter');
	const body = page.locator('.cm-live-quoted').last();
	await body.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Shift+Home');
	await body.click({ button: 'right', position: { x: 40, y: 12 } });
	const menu = page.getByRole('menu', { name: 'Format text' });
	await expect(menu).toBeFocused();
	const bold = menu.getByRole('menuitemcheckbox', { name: /^Bold/ });
	await expect(bold).not.toBeChecked();
	await bold.click();
	await expect(page.locator('.cm-content')).toBeFocused();
	await expect(body.locator('.cm-live-bold')).toHaveText('Green apples');
	expect((await lines(page))[3]).toBe('> **Green apples**');
	await page.keyboard.press('Shift+F10');
	await expect(bold).toBeChecked();
	await page.keyboard.press('Escape');
	await expect(menu).toHaveCount(0);
	await expect(page.locator('.cm-content')).toBeFocused();
	await page.keyboard.press('Shift+ArrowRight');
	await page.keyboard.insertText('rape');
	expect((await lines(page))[3]).toBe('> **Grape**');
});

test('the text menu targets the clicked word in Add, supports undo and leaves the form open', async ({ page }) => {
	await start(page, false);
	const add = await openAdd(page);
	await add.getByRole('radio', { name: 'Note' }).click();
	const text = add.getByRole('textbox', { name: 'Note text' });
	await text.fill('Green apples');
	await page.keyboard.press('Control+End');
	const line = add.locator('.cm-line');
	await line.click({ button: 'right', position: { x: 15, y: 14 } });
	const menu = add.getByRole('menu', { name: 'Format text' });
	await menu.getByRole('menuitemcheckbox', { name: /^Bold/ }).click();
	await expect(text).toBeFocused();
	await expect(text.locator('.cm-live-bold')).toHaveText('Green');
	await page.keyboard.press('Control+z');
	await expect(text.locator('.cm-live-bold')).toHaveCount(0);
	await expect(line).toHaveText('Green apples');
	await line.click({ button: 'right', modifiers: ['Shift'], position: { x: 15, y: 14 } });
	await expect(menu).toHaveCount(0);
});

test('Copy gives the text as it is written, what is not drawn too', async ({ page }) => {
	const body = 'Before **bold**\nInline $x^2$\n\n$$\n\\frac{a}{b}\n$$\n\n> [!NOTE] Plan\n\nAfter';
	await openNewNote(page, body);
	await page.getByText('After', { exact: true }).click();
	await page.keyboard.press('Control+a');
	await page.evaluate(() => {
		document.addEventListener('copy', (event) => {
			document.body.dataset.copied = event.clipboardData?.getData('text/plain');
		}, { once: true });
	});
	await page.keyboard.press('Shift+F10');
	await page.getByRole('menuitem', { name: /^Copy/ }).click();
	await expect(page.locator('body')).toHaveAttribute('data-copied', 'Field notes\n\n' + body);
});

test('the text menu goes by the keyboard, and there is none when locked', async ({ page }) => {
	await openNewNote(page, 'Green apples');
	const line = page.locator('.cm-line').last();
	await line.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Control+Shift+ArrowLeft');
	const menu = page.getByRole('menu', { name: 'Format text' });
	for (const expected of ['Green **apples**', 'Green apples']) {
		await page.keyboard.press('Shift+F10');
		await expect(menu).toBeFocused();
		await page.keyboard.press('ArrowDown');
		await page.keyboard.press('Enter');
		await expect.poll(async () => (await lines(page)).at(-1)).toBe(expected);
	}
	await lockNote(page);
	await line.click({ button: 'right', position: { x: 15, y: 14 } });
	await expect(menu).toHaveCount(0);
});

test('a backward selection in a quote keeps its direction across bold and Shift+ArrowRight', async ({ page }) => {
	await openNewNote(page, '> Plan\n> Blue lake');
	await page.locator('.cm-live-quoted').last().click();
	await page.keyboard.press('End');
	await page.keyboard.press('Control+Shift+ArrowLeft');
	await page.keyboard.press('Control+b');
	await page.keyboard.press('Shift+ArrowRight');
	await page.keyboard.insertText('ime');
	expect((await lines(page)).at(-1)).toBe('> Blue **lime**');
});

test('dragging over styled text keeps the layout and the selection visible inside a quote', async ({ page }) => {
	await openNewNote(page, '> Reminder\n> Some **important** words\n> Another line\n\nAfter');
	const position = (word: string, offset: number) => page.locator('.cm-content').evaluate((el, [word, offset]) => {
		const walk = document.createTreeWalker(el, NodeFilter.SHOW_TEXT);
		while (walk.nextNode()) {
			const node = walk.currentNode;
			if (!node.textContent?.includes(word)) continue;
			const range = document.createRange();
			range.setStart(node, node.textContent.indexOf(word) + offset);
			range.collapse(true);
			const box = range.getBoundingClientRect();
			return { x: box.x, y: box.y + box.height / 2 };
		}
		throw new Error('Missing word');
	}, [word, offset] as const);
	const start = await position('Some', 0);
	const end = await position('Another', 7);
	await page.mouse.move(start.x + 1, start.y);
	await page.mouse.down();
	await page.mouse.move(end.x, end.y, { steps: 8 });
	await page.mouse.up();
	await expect.poll(() => page.evaluate(() => getSelection()?.toString())).toMatch(/Some important words\s+Another/);
	expect(await position('Another', 7)).toEqual(end);
	await expect(page.locator('.cm-selectionLayer')).toHaveCSS('z-index', '1');
	await expect(page.locator('.cm-selectionBackground').first()).toBeVisible();
	await page.keyboard.insertText('New');
	expect((await lines(page)).slice(2, 4)).toEqual(['> Reminder', '> New line']);
	await page.keyboard.press('Control+z');
	expect((await lines(page)).slice(2, 5)).toEqual(['> Reminder', '> Some **important** words', '> Another line']);
	await expect(page.locator('.cm-live-bold')).toHaveText('important');
});

test('a character composed over a selection replaces it, and one undo brings the selection back', async ({ page }) => {
	await openNewNote(page, 'One two three');
	await page.locator('.cm-content').click();
	const before = await noteText(page);
	// what CodeMirror does with a composition over several lines, such as à from a dead key: out with the selection, then
	// in with the character, right after. The note, told of both, gives the first back when the second is already there.
	await page.locator('.cm-content').evaluate(async (el) => {
		const { view } = (el as unknown as { cmTile: { root: { view: { state: { doc: { toString(): string } }; dispatch(spec: object): void } } } }).cmTile.root;
		const at = view.state.doc.toString().indexOf('two');
		view.dispatch({ changes: { from: at, to: at + 3 }, userEvent: 'input' });
		await null;
		view.dispatch({ changes: { from: at, insert: 'à' }, selection: { anchor: at + 1 }, userEvent: 'input.type.compose' });
	});
	await expect.poll(() => noteText(page)).toContain('One à three');
	await page.keyboard.press('Control+z');
	expect(await noteText(page)).toBe(before);
	await page.keyboard.press('Control+Shift+z');
	expect(await noteText(page)).toContain('One à three');
});

test('Shift+ArrowDown selects through each blank line without including the next paragraph', async ({ page }) => {
	await openNewNote(page, 'Before\n\n\n  \n\nAfter');
	const lines = page.locator('.cm-line');
	await lines.filter({ hasText: /^Before$/ }).click();
	await page.keyboard.press('End');
	for (let i = 0; i < 4; i++) await page.keyboard.press('Shift+ArrowDown');
	await page.keyboard.press('Delete');
	await expect(lines).toHaveText(['Field notes', '', 'Before', 'After']);
	await page.keyboard.press('Control+z');
	await expect.poll(() => lines.allTextContents()).toEqual(['Field notes', '', 'Before', '', '', '  ', '', 'After']);
});

test('dragging across blank lines and collapsing the selection keeps the paragraphs in place', async ({ page }) => {
	await openNewNote(page, 'Before\n\n\nAfter');
	const lines = page.locator('.cm-line');
	const first = (await lines.nth(3).boundingBox())!;
	const second = (await lines.nth(4).boundingBox())!;
	const after = lines.last();
	const before = (await after.boundingBox())!.y;
	await page.mouse.move(first.x + 2, first.y + first.height / 2);
	await page.mouse.down();
	await page.mouse.move(second.x + 2, second.y + second.height / 2, { steps: 5 });
	await page.mouse.up();
	await expect.poll(() => page.evaluate(() => getSelection()?.isCollapsed)).toBe(false);
	expect((await after.boundingBox())!.y).toBeCloseTo(before);
	await page.keyboard.press('ArrowLeft');
	expect((await after.boundingBox())!.y).toBeCloseTo(before);
	await page.keyboard.insertText('Here');
	await expect(lines).toHaveText(['Field notes', '', 'Before', 'Here', '', 'After']);
});

test('Enter exits an empty bullet, checkbox or number on the same line and keeps the previous item', async ({ page }) => {
	await openNewNote(page, '- Bread');
	const text = page.locator('.cm-content');
	await text.click();
	await page.keyboard.press('Control+End');
	await page.keyboard.press('Enter');
	expect((await lines(page)).at(-1)).toBe('- ');
	await page.keyboard.press('Enter');
	await expect(page.locator('.cm-line')).toHaveCount(4);
	await expect(page.locator('.cm-line').last()).toHaveText('');
	await page.keyboard.press('Control+z');
	expect((await lines(page)).at(-1)).toBe('- ');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Outside');
	expect(await lines(page)).toEqual(['Field notes', '', '- Bread', 'Outside']);
	for (const marker of ['1. ', '- [ ] ', '+ ', '* ']) {
		await page.keyboard.press('Control+End');
		await page.keyboard.press('Enter');
		await page.keyboard.press('Enter');
		await page.keyboard.type(marker + 'Milk');
		await page.keyboard.press('Enter');
		await page.keyboard.type('   ');
		await page.keyboard.press('Enter');
		await page.keyboard.type('Free text');
		expect((await lines(page)).slice(-2)).toEqual([marker + 'Milk', 'Free text']);
	}
});

test('Enter leaves literal code intact', async ({ page }) => {
	await openNewNote(page, 'Words');
	await setNote(page, 'Words\n\n~~~text\n- ¦');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Example');
	expect((await lines(page)).slice(-2)).toEqual(['- ', 'Example']);
});

test('a code block keeps its wrapping, typography and text position as the caret enters and leaves', async ({ page }) => {
	const wide = '    const source = "' + 'a long line of code '.repeat(8) + '";';
	await openNewNote(page, ['```js', wide, '    return 12345;', '```', '', 'After the block'].join('\n'));
	await page.setViewportSize({ width: 640, height: 900 });
	const editor = page.locator('.cm-content');
	const code = page.locator('.cm-live-code-body');
	const after = page.getByText('After the block', { exact: true });
	await after.click();
	const measure = () => code.first().evaluate((line) => {
		const { x, y, width, height } = line.getBoundingClientRect();
		const style = getComputedStyle(line);
		return { x, y, width, height, font: style.fontFamily, size: style.fontSize, background: style.backgroundColor, lineHeight: style.lineHeight };
	});
	const resting = await measure();
	const point = await code.last().evaluate((line) => {
		// the number is a piece of its own, in its colour
		const walk = document.createTreeWalker(line, NodeFilter.SHOW_TEXT);
		let text = walk.nextNode()!;
		while (!text.textContent!.includes('3')) text = walk.nextNode()!;
		const at = text.textContent!.indexOf('3');
		const range = document.createRange();
		range.setStart(text, at);
		range.collapse(true);
		const { x, y, height } = range.getBoundingClientRect();
		return { x, y: y + height / 2 };
	});
	await page.mouse.click(point.x + 0.1, point.y);
	await expect(editor).toBeFocused();
	await page.keyboard.insertText('0');
	await expect(code.last()).toHaveText('return 120345;');
	await expect.poll(measure).toEqual(resting);
	await after.click();
	await expect.poll(measure).toEqual(resting);
	await lockNote(page);
	await expect.poll(measure).toEqual(resting);
	await expect(page.getByRole('button', { name: 'Copy code' })).toHaveCount(1);
});
