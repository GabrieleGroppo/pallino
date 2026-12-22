import { expect, test, type Page } from '@playwright/test';
import { lockNote, markdownMode, start, unlockNote } from './helpers';

async function openNote(page: Page, body: string) {
	await start(page, false);
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('Field notes\n\n' + body);
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: 'Field notes' })).toBeVisible();
	await unlockNote(page);
}

async function dragText(page: Page, from: string, to: string, after = true, cancel = false) {
	const lines = page.locator('.cm-line');
	await lines.filter({ hasText: from }).first().hover();
	const grip = page.getByRole('button', { name: 'Move text', exact: true });
	await expect(grip).toBeVisible();
	await grip.hover();
	const target = (await lines.filter({ hasText: to }).first().boundingBox())!;
	await page.mouse.down();
	await page.mouse.move(target.x + 40, target.y + target.height * (after ? 0.8 : 0.2), { steps: 6 });
	await expect(page.locator('.cm-moveLine')).toBeVisible();
	if (cancel) await page.keyboard.press('Escape');
	await page.mouse.up();
	await expect(page.locator('.cm-movePreview')).toBeHidden();
}

test('the text handle moves paragraphs in Live and Markdown, with cancel, undo and persistence', async ({ page }) => {
	await openNote(page, 'Alpha\n\nBravo\n\nCharlie');
	const lines = page.locator('.cm-line');
	const original = ['Field notes', '', 'Alpha', '', 'Bravo', '', 'Charlie'];
	const moved = ['Field notes', '', 'Bravo', '', 'Charlie', '', 'Alpha'];
	await expect(lines).toHaveText(original);
	await dragText(page, 'Alpha', 'Charlie', true, true);
	await expect(lines).toHaveText(original);
	await dragText(page, 'Alpha', 'Charlie');
	await expect(lines).toHaveText(moved);
	await page.keyboard.press('Control+z');
	await expect(lines).toHaveText(original);
	await page.keyboard.press('Control+Shift+z');
	await expect(lines).toHaveText(moved);
	await markdownMode(page);
	await dragText(page, 'Alpha', 'Bravo', false);
	await expect(lines).toHaveText(original);
	await dragText(page, 'Bravo', 'Charlie');
	await lockNote(page);
	await page.reload();
	await expect(lines).toHaveText(['Field notes', '', 'Alpha', '', 'Charlie', '', 'Bravo']);
});

test('the text handle moves numbered items with their children and respects a multiline selection', async ({ page }) => {
	await openNote(page, '4. Alpha\n   - Child\n5. Bravo\n6. Charlie\n\nDelta\nEcho\nFox');
	await markdownMode(page);
	const lines = page.locator('.cm-line');
	await dragText(page, 'Charlie', 'Alpha', false);
	await expect(lines).toHaveText(['Field notes', '', '4. Charlie', '5. Alpha', '- Child', '6. Bravo', '', 'Delta', 'Echo', 'Fox']);
	await dragText(page, 'Child', 'Bravo');
	await expect(lines).toHaveText(['Field notes', '', '4. Charlie', '5. Bravo', '6. Alpha', '- Child', '', 'Delta', 'Echo', 'Fox']);
	await lines.filter({ hasText: 'Delta' }).click();
	await page.keyboard.press('Home');
	await page.keyboard.press('Shift+ArrowDown');
	await page.keyboard.press('Shift+End');
	await dragText(page, 'Delta', 'Fox');
	await expect(lines).toHaveText(['Field notes', '', '4. Charlie', '5. Bravo', '6. Alpha', '- Child', '', 'Fox', 'Delta', 'Echo']);
});

test('the text handle keeps a rendered table and code intact', async ({ page }) => {
	const table = ['| A | B |', '| --- | --- |', '| One | Two |'];
	const code = ['~~~js', 'const sample = 2;', '~~~'];
	await openNote(page, [...table, '', ...code, '', 'End'].join('\n'));
	await page.locator('.cm-live-table-wrap').hover();
	const grip = page.getByRole('button', { name: 'Move text', exact: true });
	await grip.hover();
	const end = (await page.locator('.cm-line', { hasText: 'End' }).boundingBox())!;
	await page.mouse.down();
	await page.mouse.move(end.x + 30, end.y + end.height - 4, { steps: 6 });
	await page.mouse.up();
	await markdownMode(page);
	await expect(page.locator('.cm-line')).toHaveText(['Field notes', '', ...code, '', 'End', '', ...table]);
	await dragText(page, 'const sample', 'End');
	await expect(page.locator('.cm-line')).toHaveText(['Field notes', '', 'End', '', ...code, '', ...table]);
});

test('the text handle is absent on phones and locked notes, including on resize', async ({ page }) => {
	await openNote(page, 'Alpha\nBravo');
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

test('Live reveals the callout type and edits the clicked word without shifting the body', async ({ page }) => {
	await openNote(page, '> [!TIP] Supplies\n> First line\n>\n> Green apples\n\nAfter');
	const title = page.locator('.cm-live-callout-first');
	await expect(title).toHaveText('Supplies');
	const body = page.locator('.cm-live-callout-last');
	const before = (await body.boundingBox())!;
	// Click between two words on the last line, with the caret initially outside the box.
	const place = await body.evaluate((el) => {
		const text = el.querySelector('.cm-live-quote')!.firstChild!;
		const range = document.createRange();
		range.setStart(text, 6);
		range.collapse(true);
		const { x, y, height } = range.getBoundingClientRect();
		return { x, y: y + height / 2 };
	});
	await page.mouse.click(place.x, place.y);
	await expect(title).toHaveText('> [!TIP] Supplies');
	await expect(page.locator('.cm-live-callout:not(.cm-live-callout-first)')).toHaveText(['> First line', '>', '> Green apples']);
	await page.keyboard.type('fresh ');
	await expect(body).toHaveText('> Green fresh apples');
	expect((await body.boundingBox())!.y).toBeCloseTo(before.y);
	await title.click();
	await page.keyboard.press('End');
	await page.keyboard.type(' for two');
	await body.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Tea');
	await page.keyboard.press('Enter');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Outside');
	await expect(title).toHaveText('Supplies for two');
	await expect(page.locator('.cm-live-callout-last')).toHaveText('Tea');
	await lockNote(page);
	const box = page.locator('[data-callout="tip"]');
	await expect(box).toContainText('Supplies for two');
	await expect(box).not.toContainText('Outside');
	await page.reload();
	await expect(box).toContainText('Green fresh apples');
	await markdownMode(page);
	await expect(page.locator('.cm-line')).toHaveText([
		'Field notes', '', '> [!TIP] Supplies for two', '> First line', '>', '> Green fresh apples', '> Tea', 'Outside', '', 'After'
	]);
});

test('the callout type is editable from the keyboard and only the active box shows its Markdown', async ({ page }) => {
	await openNote(page, 'Before\n> [!TIP] Plan\n> First\n> [!NOTE]\n> Second\nAfter');
	const headers = page.locator('.cm-live-callout-first');
	await page.getByText('Before', { exact: true }).click();
	await page.keyboard.press('ArrowDown');
	await expect(headers).toHaveText(['> [!TIP] Plan', '']);
	await expect(page.locator('.cm-live-callout-last')).toHaveText(['> First', 'Second']);
	await page.keyboard.press('Home');
	for (let i = 0; i < 4; i++) await page.keyboard.press('ArrowRight');
	for (let i = 0; i < 3; i++) await page.keyboard.press('Shift+ArrowRight');
	await page.keyboard.insertText('WARNING');
	await expect(headers.first()).toHaveText('> [!WARNING] Plan');
	await expect(headers.first()).toHaveClass(/tone-amber/);
	await page.getByText('After', { exact: true }).click();
	await page.keyboard.press('ArrowUp');
	await expect(headers).toHaveText(['Plan', '> [!NOTE]']);
	await expect(page.locator('.cm-live-callout-last')).toHaveText(['First', '> Second']);
	await lockNote(page);
	await expect(page.locator('[data-callout="warning"]')).toContainText('Plan');
	await expect(page.locator('[data-callout="note"]')).toContainText('Second');
});

test('Home, Backspace and undo keep the callout prefix, folding follows edits above it', async ({ page }) => {
	await openNote(page, '> [!NOTE]- Plan\n> First\n> Second\n\nAfter');
	const title = page.locator('.cm-live-callout-first');
	await title.locator('.cm-callout-marker > svg').click();
	await expect(title).toHaveText('> [!NOTE]- Plan');
	await expect(page.locator('.cm-content')).not.toContainText('Second');
	await page.keyboard.press('ArrowLeft');
	await page.keyboard.press('ArrowRight');
	await page.keyboard.type('New ');
	await expect(title).toHaveText('> [!NOTE]- New Plan');
	await page.getByRole('button', { name: 'Expand callout' }).click();
	const last = page.locator('.cm-live-callout-last');
	await expect(last).toHaveText('> Second');
	await last.click();
	await page.keyboard.press('Home');
	await page.keyboard.type('New ');
	await expect(last).toHaveText('> New Second');
	await page.keyboard.press('Home');
	await page.keyboard.press('Backspace');
	await expect(last).toHaveText('> FirstNew Second');
	await page.keyboard.press('Control+z');
	await expect(last).toHaveText('> New Second');
	await page.keyboard.press('Control+Home');
	await page.keyboard.press('Enter');
	await expect(last).toHaveText('New Second');
	await page.getByRole('button', { name: 'Collapse callout' }).click();
	await expect(page.locator('.cm-content')).not.toContainText('New Second');
	await page.getByRole('button', { name: 'Expand callout' }).click();
	await expect(last).toHaveText('> New Second');
});

test('locking a note keeps its undo history and the search panel follows the lock', async ({ page }) => {
	await openNote(page, 'Before');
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
	await expect(page.locator('.preview')).toContainText('Before 🚀 after');
});

test('a drag over a checkbox leaves it alone, a click changes just that item, including after reload', async ({ page }) => {
	await openNote(page, '- [ ] Apples\n- [ ] Bread\n- [x] Tea');
	await lockNote(page);
	const boxes = page.locator('.preview .cm-live-box');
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
	await markdownMode(page);
	await expect(page.locator('.cm-line')).toHaveText(['Field notes', '', '- [ ] Apples', '- [x] Bread', '- [x] Tea']);
});

test('code samples stay literal when read, unlocked, and read again', async ({ page }) => {
	const errors: Error[] = [];
	page.on('pageerror', (e) => errors.push(e));
	const sample = ['> [!NOTE] A sample', '> Just code', '![Sample](img/sample.webp)', '- [ ] Example'];
	await openNote(page, ['~~~md', ...sample, '~~~', '', '> [!NOTE] Actual note', '> Words'].join('\n'));
	for (let i = 0; i < 3; i++) {
		await lockNote(page);
		await expect(page.locator('.preview .cm-live-callout-box')).toHaveCount(1);
		await expect(page.locator('.preview .cm-live-code-body')).toHaveText(sample);
		await expect(page.locator('.preview .cm-live-box')).toHaveCount(0);
		await unlockNote(page);
	}
	expect(errors).toEqual([]);
});

test('searching past the viewport while locked and unlocking keeps the match in sight', async ({ page }) => {
	const body = Array.from({ length: 950 }, (_, i) => 'Observation ' + i).join('\n');
	await openNote(page, body);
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
	await openNote(page, '- Apples\n- Pears\n\n1. First\n2. Second\n\n- [ ] Bread\n- [x] Tea');
	await expect(page.locator('.cm-live-list-at')).toHaveCount(0);
	const pears = page.locator('.cm-line', { hasText: 'Pears' });
	await pears.click();
	await page.keyboard.press('End');
	await page.keyboard.press('ArrowLeft');
	await page.keyboard.press('Shift+F10');
	await page.getByRole('menuitem', { name: 'Manage list' }).click();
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
	await openNote(page, prefix + '\n- [ ] Blue\n- [ ] Green\n- [ ] Red');
	await lockNote(page);
	const scroller = page.locator('.preview');
	await scroller.evaluate((el) => (el.scrollTop = el.scrollHeight));
	await expect(scroller.getByRole('checkbox', { name: 'Blue' })).toBeVisible();
	await expect(scroller.locator('.cm-live-list')).toHaveCount(0);
	await unlockNote(page);
	await page.locator('.cm-line', { hasText: 'Green' }).click();
	await page.getByRole('button', { name: 'Lists', exact: true }).click();
	await page.getByRole('menuitemcheckbox', { name: 'Manage list' }).click();
	const list = page.getByRole('dialog', { name: 'List' });
	await list.getByRole('switch', { name: 'Checked to the bottom' }).click();
	await list.getByRole('button', { name: 'Done' }).click();
	await lockNote(page);
	await scroller.getByRole('checkbox', { name: 'Blue' }).click();
	await expect(scroller.getByRole('checkbox', { name: 'Blue' })).toBeChecked();
	await page.reload();
	await expect(scroller.getByRole('checkbox', { name: 'Blue' })).toBeChecked();
	await expect(scroller.locator('.cm-live-list')).toHaveCount(0);
	await markdownMode(page);
	await expect(page.locator('.cm-line').last()).toHaveText('- [x] Blue');
	await expect(page.locator('.cm-line').filter({ hasText: '- [ ] Green' })).toHaveCount(1);
});

test('a line that has nowhere to move to leaves the page where it is', async ({ page }) => {
	await openNote(page, 'One\nTwo');
	const top = () => page.locator('[data-scroller]').evaluate((e) => e.scrollTop);
	for (const [line, key] of [['Two', 'Alt+ArrowDown'], ['Field notes', 'Alt+ArrowUp']] as const) {
		// half way, so that there is room to scroll on both sides
		await page.locator('.cm-line').filter({ hasText: line }).last().click();
		await page.locator('[data-scroller]').evaluate((e) => (e.scrollTop = 60));
		const before = await top();
		expect(before).toBeGreaterThan(0);
		await page.keyboard.press(key);
		// the browser's own scroll goes on for a while
		await page.waitForTimeout(400);
		expect(await top(), key).toBe(before);
	}
	await markdownMode(page);
	await expect(page.locator('.cm-line')).toHaveText(['Field notes', '', 'One', 'Two']);
});

test('pasting an item renumbers the list in one undo step', async ({ page }) => {
	await openNote(page, '4. First\n5. Last');
	await markdownMode(page);
	const lines = page.locator('.cm-line');
	await lines.last().click();
	await page.keyboard.press('Home');
	await page.locator('.cm-content').evaluate((el) => {
		const clipboardData = new DataTransfer();
		clipboardData.setData('text/plain', '9. New\n');
		const paste = new ClipboardEvent('paste', { bubbles: true, cancelable: true });
		Object.defineProperty(paste, 'clipboardData', { value: clipboardData });
		el.dispatchEvent(paste);
	});
	await expect(lines).toHaveText(['Field notes', '', '4. First', '5. New', '6. Last']);
	await page.keyboard.press('Control+z');
	await expect(lines).toHaveText(['Field notes', '', '4. First', '5. Last']);
});

test('in Add a new callout keeps text, including a multiline paste replacing a selection', async ({ page }) => {
	await start(page, false);
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	const text = add.getByRole('textbox', { name: 'Note text' });
	await text.fill('Field notes');
	await page.keyboard.press('Control+End');
	await page.keyboard.press('Enter');
	await add.getByRole('button', { name: 'More formatting' }).click();
	await add.getByRole('menuitemcheckbox', { name: /^Callout/ }).click();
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
	await expect(add.locator('.cm-live-callout-last')).toHaveText('> last');
	await page.keyboard.press('Control+z');
	await expect(add.locator('.cm-live-callout-last')).toHaveText('> Keep old');
	await page.keyboard.press('Control+Shift+z');
	await add.getByRole('button', { name: 'Save' }).click();
	await markdownMode(page);
	await expect(page.locator('.cm-content')).toContainText('> [!NOTE]> Keep this> next> last');
});

test('right click highlights a backward selection in a callout and keeps its prefix', async ({ page }) => {
	await openNote(page, '> [!TIP] Supplies\n> Green apples\n\nAfter');
	const body = page.locator('.cm-live-callout-last');
	await body.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Shift+Home');
	await body.locator('.cm-live-quote').click({ button: 'right', position: { x: 20, y: 10 } });
	const menu = page.getByRole('menu', { name: 'Format text' });
	await expect(menu).toBeFocused();
	await expect(body).toHaveText('> Green apples');
	const highlight = menu.getByRole('menuitemcheckbox', { name: /^Highlight/ });
	await expect(highlight).not.toBeChecked();
	await highlight.click();
	await expect(page.locator('.cm-content')).toBeFocused();
	await expect(body.locator('.cm-live-highlight')).toHaveText('Green apples');
	await expect(body).toHaveText('> ==Green apples==');
	await page.keyboard.press('Shift+F10');
	await expect(highlight).toBeChecked();
	await page.keyboard.press('Escape');
	await expect(menu).toHaveCount(0);
	await expect(page.locator('.cm-content')).toBeFocused();
	await page.keyboard.press('Shift+ArrowRight');
	await page.keyboard.insertText('rape');
	await markdownMode(page);
	await expect(page.locator('.cm-line').nth(3)).toHaveText('> ==Grape==');
});

test('the text menu targets the clicked word in Add, supports undo and leaves the form open', async ({ page }) => {
	await start(page, false);
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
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

test('select all keeps formulas in place and Copy includes the original LaTeX', async ({ page }) => {
	const body = 'Before\nInline $x^2$\n\n$$\n\\frac{a}{b}\n$$\n\nAfter';
	await openNote(page, body);
	await page.getByText('Before', { exact: true }).click();
	const formula = page.locator('.cm-live-math .katex-display');
	await expect(formula).toBeVisible();
	const after = page.getByText('After', { exact: true });
	const y = (await after.boundingBox())!.y;
	await page.keyboard.press('Control+a');
	await expect(formula).toBeVisible();
	await expect(page.locator('.cm-live-formula .katex')).toBeVisible();
	expect((await after.boundingBox())!.y).toBeCloseTo(y);
	await page.evaluate(() => {
		document.addEventListener('copy', (event) => {
			document.body.dataset.copied = event.clipboardData?.getData('text/plain');
		}, { once: true });
	});
	await page.keyboard.press('Shift+F10');
	await page.getByRole('menuitem', { name: /^Copy/ }).click();
	await expect(page.locator('body')).toHaveAttribute('data-copied', 'Field notes\n\n' + body);
	await formula.click();
	await expect(page.locator('.cm-line').filter({ hasText: '\\frac{a}{b}' })).toBeVisible();
});

test('the Markdown text menu toggles a highlight and is unavailable when locked', async ({ page }) => {
	await openNote(page, 'Green apples');
	await markdownMode(page);
	const line = page.locator('.cm-line').last();
	await line.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Control+Shift+ArrowLeft');
	const menu = page.getByRole('menu', { name: 'Format text' });
	for (const expected of ['Green ==apples==', 'Green apples']) {
		await page.keyboard.press('Shift+F10');
		await expect(menu).toBeFocused();
		await page.keyboard.press('ArrowDown');
		await page.keyboard.press('Enter');
		await expect(line).toHaveText(expected);
	}
	await lockNote(page);
	await line.click({ button: 'right', position: { x: 15, y: 14 } });
	await expect(menu).toHaveCount(0);
});

test('a backward selection in a callout keeps its direction across bold and Shift+ArrowRight', async ({ page }) => {
	await openNote(page, '> [!NOTE] Plan\n> Blue lake');
	const last = page.locator('.cm-live-callout-last');
	await last.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Control+Shift+ArrowLeft');
	await page.keyboard.press('Control+b');
	await page.keyboard.press('Shift+ArrowRight');
	await page.keyboard.insertText('ime');
	await markdownMode(page);
	await expect(page.locator('.cm-line').last()).toHaveText('> Blue **lime**');
});

test('dragging over styled text keeps the layout and the selection visible inside a callout', async ({ page }) => {
	await openNote(page, '> [!NOTE] Reminder\n> Some **important** words\n> Another line\n\nAfter');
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
	await expect(page.locator('.cm-live-callout-last')).toHaveText('> New line');
	await page.keyboard.press('Control+z');
	await expect(page.locator('.cm-live-callout-last')).toHaveText('> Another line');
	await expect(page.locator('.cm-live-bold')).toHaveText('important');
});

test('Shift+ArrowDown selects through each blank line without including the next paragraph', async ({ page }) => {
	await openNote(page, 'Before\n\n\n  \n\nAfter');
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
	await openNote(page, 'Before\n\n\nAfter');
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
	await openNote(page, '- Bread');
	const text = page.locator('.cm-content');
	await text.click();
	await page.keyboard.press('Control+End');
	await page.keyboard.press('Enter');
	await expect(page.locator('.cm-line').last()).toHaveText('- ');
	await page.keyboard.press('Enter');
	await expect(page.locator('.cm-line')).toHaveCount(4);
	await expect(page.locator('.cm-line').last()).toHaveText('');
	await page.keyboard.press('Control+z');
	await expect(page.locator('.cm-line').last()).toHaveText('- ');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Outside');
	await markdownMode(page);
	await expect(page.locator('.cm-line')).toHaveText(['Field notes', '', '- Bread', 'Outside']);
	for (const marker of ['1. ', '- [ ] ', '+ ', '* ']) {
		await page.keyboard.press('Control+End');
		await page.keyboard.press('Enter');
		await page.keyboard.press('Enter');
		await page.keyboard.type(marker + 'Milk');
		await page.keyboard.press('Enter');
		await page.keyboard.type('   ');
		await page.keyboard.press('Enter');
		await page.keyboard.type('Free text');
		const lines = await page.locator('.cm-line').allTextContents();
		expect(lines.slice(-2)).toEqual([marker + 'Milk', 'Free text']);
	}
});

test('exiting an empty list in a callout keeps the box, and Enter leaves literal code intact', async ({ page }) => {
	await openNote(page, '> [!NOTE] Plan\n> - [ ] One\n> - [ ]');
	const last = page.locator('.cm-live-callout-last');
	await last.click();
	await page.keyboard.press('End');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Still inside');
	await expect(last).toHaveText('> Still inside');
	await markdownMode(page);
	await expect(page.locator('.cm-line').last()).toHaveText('> Still inside');
	await page.keyboard.press('Control+End');
	await page.keyboard.insertText('\n\n~~~text\n- ');
	await page.keyboard.press('Enter');
	await page.keyboard.type('Example');
	expect((await page.locator('.cm-line').allTextContents()).slice(-2)).toEqual(['- ', 'Example']);
});

test('a code block keeps its wrapping, typography and text position as the caret enters and leaves', async ({ page }) => {
	await page.setViewportSize({ width: 640, height: 900 });
	const wide = '    const source = "' + 'a long line of code '.repeat(8) + '";';
	await openNote(page, ['```js', wide, '    return 12345;', '```', '', 'After the block'].join('\n'));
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
