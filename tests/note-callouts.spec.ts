import { expect, test } from '@playwright/test';
import { lockNote, noteText, openNewNote, setNote } from './helpers';

/* What a note can have, a callout can have in it: styles, lists, code, tables, formulas; written and locked. */

const callout = [
	'> [!WARNING] Before **you** go',
	'> Some **bold**, _under_ and ==lit== words, `code` and [a link](https://example.org).',
	'>',
	'> - [ ] milk',
	'> - [x] eggs',
	'> 1. one',
	'>    a. in',
	'>',
	'> | A | B |',
	'> | --- | --- |',
	'> | 1 | **2** |',
	'>',
	'> ```js',
	'> const a = 1;',
	'> ```',
	'>',
	'> $$',
	'> x^2',
	'> $$'
].join('\n');

test.describe('A callout', () => {
	test('has its formatting drawn while the note is written and when it is locked', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `${callout}\n\nEnd`);
		const note = page.locator('.cm-content');
		const check = async () => {
			await expect(note).not.toContainText('[!WARNING]');
			await expect(note).not.toContainText('**');
			await expect(note).not.toContainText('==');
			// the fences keep their room, over and under the code, out of sight
			for (const fence of await note.getByText('```').all()) await expect(fence).toHaveCSS('opacity', '0');
			await expect(note).toContainText('Some bold, under and lit words, code and a link.');
			await expect(note.locator('table td')).toHaveText(['1', '2']);
			await expect(note.locator('.katex').first()).toBeVisible();
			await expect(note.getByText('const a = 1;')).toBeVisible();
			await expect(note.getByRole('checkbox')).toHaveCount(2);
			await expect(note).toContainText('a.');
		};
		await check();
		await lockNote(page);
		await check();
	});

	test('ticks its to-dos and keeps its text as it is written', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `${callout}\n\nEnd`);
		await page.locator('.cm-content').getByRole('checkbox').first().click();
		await expect.poll(() => noteText(page)).toBe(`${callout.replace('- [ ] milk', '- [x] milk')}\n\nEnd`);
	});

	test('takes the styles and the blocks of the bar and of "/", all in it', async ({ page }) => {
		await openNewNote(page, 'x');
		const bar = page.getByRole('toolbar', { name: 'Formatting' });
		await setNote(page, '> [!NOTE] T\n> one two¦');
		await page.keyboard.press('Control+Shift+ArrowLeft');
		await bar.getByRole('button', { name: 'Bold', exact: true }).click();
		expect(await noteText(page)).toBe('> [!NOTE] T\n> one **two**');
		await bar.getByRole('button', { name: 'Lists', exact: true }).click();
		await bar.getByRole('menuitemcheckbox', { name: /^Bulleted list/ }).click();
		expect(await noteText(page)).toBe('> [!NOTE] T\n> - one **two**');
		await page.keyboard.press('End');
		await page.keyboard.press('Enter');
		await page.keyboard.type('three');
		expect(await noteText(page)).toBe('> [!NOTE] T\n> - one **two**\n> - three');
		for (const [typed, made] of [
			['code', '> ```'],
			['table', '> | '],
			['formula', '> $$']
		]) {
			await setNote(page, '> [!NOTE] T\n> words\n> ¦\n\nEnd');
			await page.keyboard.type(`/${typed}`);
			await expect(page.getByRole('listbox')).toBeVisible();
			await page.keyboard.press('Enter');
			await expect(page.getByRole('listbox')).toBeHidden();
			const lines = (await noteText(page)).split('\n');
			expect(lines.some((l) => l.startsWith(made))).toBe(true);
			// nothing of it out of the callout
			const end = lines.indexOf('End');
			expect(lines.slice(0, end - 1).every((l) => l.startsWith('>'))).toBe(true);
			expect(lines[end - 1]).toBe('');
		}
	});

	test('keeps the numbers of its code and its formulas as they are written', async ({ page }) => {
		await openNewNote(page, 'x');
		for (const [open, close] of [['```', '```'], ['$$', '$$']]) {
			const text = `> [!NOTE] T\n> ${open}\n> 1. one\n> 1. two¦\n> a. x\n> a. y\n> ${close}\n\nEnd`;
			await setNote(page, text);
			await page.keyboard.press('Enter');
			await page.keyboard.type('1. z');
			expect(await noteText(page)).toBe(text.replace('¦', '\n> 1. z'));
		}
	});
});
