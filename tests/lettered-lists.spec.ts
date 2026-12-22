import { expect, test } from '@playwright/test';
import { lockNote, noteText, openNewNote, setNote } from './helpers';

/* Lists with letters, "a." and "b)", written as the numbered ones are. */

test.describe('A list with letters', () => {
	test('goes on with Enter, takes its letters again, and is left by an empty item', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '');
		await page.keyboard.type('a. one');
		await page.keyboard.press('Enter');
		await page.keyboard.type('two');
		await page.keyboard.press('Enter');
		expect(await noteText(page)).toBe('a. one\nb. two\nc. ');
		await page.keyboard.press('Enter');
		expect(await noteText(page)).toBe('a. one\nb. two\n');
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe('a. one\nb. two\nc. ');
		// one more in the middle, one taken out, the first taken out
		await setNote(page, 'a. one¦\nb. two\nc. three');
		await page.keyboard.press('Enter');
		await page.keyboard.type('new');
		expect(await noteText(page)).toBe('a. one\nb. new\nc. two\nd. three');
		await page.keyboard.press('Control+Shift+k');
		expect(await noteText(page)).toBe('a. one\nb. two\nc. three');
		await setNote(page, 'a. ¦one\nb. two\nc. three');
		await page.keyboard.press('Control+Shift+k');
		expect(await noteText(page)).toBe('a. two\nb. three');
		await setNote(page, `${Array.from({ length: 26 }, (_, i) => String.fromCharCode(97 + i) + ') w').join('\n')}`);
		await page.keyboard.press('Enter');
		expect((await noteText(page)).endsWith('z) w\naa) ')).toBe(true);
	});

	test('goes under a number, in with Tab, out with Shift Tab, in a callout', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '1. x\n   a. in\n   b. two¦\n2. y');
		await page.keyboard.press('Enter');
		await page.keyboard.type('three');
		expect(await noteText(page)).toBe('1. x\n   a. in\n   b. two\n   c. three\n2. y');
		await setNote(page, 'a. one\nb. two');
		await page.keyboard.press('Tab');
		expect(await noteText(page)).toMatch(/^a\. one\n\s+a\. two$/);
		await page.keyboard.press('Shift+Tab');
		expect(await noteText(page)).toBe('a. one\nb. two');
		await setNote(page, '> [!NOTE] T\n> a. one');
		await page.keyboard.press('Enter');
		await page.keyboard.type('two');
		expect(await noteText(page)).toBe('> [!NOTE] T\n> a. one\n> b. two');
	});

	test('is only what starts from a: words, code and other letters stay as they are written', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'e. g. this');
		await page.keyboard.press('Enter');
		await page.keyboard.type('more');
		expect(await noteText(page)).toBe('e. g. this\nmore');
		await setNote(page, '```\na. x¦\n```');
		await page.keyboard.press('Enter');
		await page.keyboard.type('y');
		expect(await noteText(page)).toBe('```\na. x\ny\n```');
		// lines put in between don't change words that look like items
		await setNote(page, 'x. one\nc. two¦');
		await page.keyboard.press('Enter');
		await page.keyboard.type('b. three');
		expect(await noteText(page)).toBe('x. one\nc. two\nb. three');
	});

	test('is made by the bar and by "/", and is drawn as a list, written and locked', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'one\ntwo');
		await page.keyboard.press('Control+a');
		const bar = page.getByRole('toolbar', { name: 'Formatting' });
		const choose = async (name: RegExp) => {
			await bar.getByRole('button', { name: 'Lists', exact: true }).click();
			await bar.getByRole('menuitemcheckbox', { name }).click();
		};
		await choose(/^Lettered list/);
		expect(await noteText(page)).toBe('a. one\nb. two');
		await bar.getByRole('button', { name: 'Lists', exact: true }).click();
		await expect(bar.getByRole('menuitemcheckbox', { name: /^Lettered list/ })).toHaveAttribute('aria-checked', 'true');
		await bar.getByRole('menuitemcheckbox', { name: /^Numbered list/ }).click();
		expect(await noteText(page)).toBe('1. one\n2. two');
		await choose(/^Lettered list/);
		await choose(/^Lettered list/);
		expect(await noteText(page)).toBe('one\ntwo');
		await setNote(page, 'one\n');
		await page.keyboard.type('/lett');
		await expect(page.getByRole('option', { name: /Lettered list/ })).toBeVisible();
		await page.keyboard.press('Enter');
		await page.keyboard.type('first');
		expect(await noteText(page)).toBe('one\na. first');
		// under the words, not under the letter, as far in as a number's
		await setNote(page, 'a. first\nb. second\n   1. in\n\n1. one\n\ne. g. words\n\nEnd');
		const left = (words: string) =>
			page.evaluate((words) => {
				const walk = document.createTreeWalker(document.querySelector('.cm-content')!, NodeFilter.SHOW_TEXT);
				for (let t = walk.nextNode(); t; t = walk.nextNode()) {
					const at = t.textContent!.indexOf(words);
					if (at < 0) continue;
					const range = document.createRange();
					range.setStart(t, at);
					range.setEnd(t, at + words.length);
					return Math.round(range.getBoundingClientRect().left);
				}
				return null;
			}, words);
		for (const locked of [false, true]) {
			if (locked) await lockNote(page);
			expect(await left('second')).toBe(await left('first'));
			expect(await left('one')).toBe(await left('first'));
			expect(await left('in')).toBeGreaterThan((await left('first'))!);
			expect(await left('e. g. words')).toBeLessThan((await left('first'))!);
		}
	});

	test('can be put in another order from Manage list', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, 'a. one\nb. two¦\nc. three');
		const bar = page.getByRole('toolbar', { name: 'Formatting' });
		await bar.getByRole('button', { name: 'Lists', exact: true }).click();
		await bar.getByRole('menuitemcheckbox', { name: /^Manage list/ }).click();
		const rows = page.locator('[data-row]');
		await expect(rows.locator('.mark')).toHaveText(['a.', 'b.', 'c.']);
		await rows.first().getByRole('button', { name: /^Move/ }).focus();
		await page.keyboard.press('ArrowDown');
		await page.getByRole('button', { name: 'Done', exact: true }).click();
		expect(await noteText(page)).toBe('a. two\nb. one\nc. three');
	});
});
