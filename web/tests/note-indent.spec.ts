import { expect, test, type Page } from '@playwright/test';
import { noteText, openNewNote, setNote } from './helpers';

/* How far in the lines are written: Tab, Shift Tab and Enter in code, in lists and in quotes (ui/notes/indent.ts). */

async function press(page: Page, ...keys: string[]) {
	for (const key of keys) await page.keyboard.press(key);
}

const JAVA = [
	'```java', 'public static void main(String[] args) {', '\tint var = 0;', '\tvar x = 7;', '\tx+y=10;', '', '\treturn;', '}', '```', ''
].join('\n');

test.describe('Written further in', () => {
	test('code, key by key', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '¦');
		await page.keyboard.type('```java');
		await press(page, 'Enter');
		await page.keyboard.type('public static void main(String[] args) {');
		await press(page, 'Enter', 'Tab');
		await page.keyboard.type('int var = 0;');
		await press(page, 'Enter');
		await page.keyboard.type('var x = 7;');
		await press(page, 'Enter');
		await page.keyboard.type('x+y=10;');
		// the empty line keeps nothing, and the one after it is as far in as before
		await press(page, 'Enter', 'Enter');
		await page.keyboard.type('return;');
		await press(page, 'Enter', 'Shift+Tab');
		await page.keyboard.type('}');
		await press(page, 'Enter');
		await page.keyboard.type('```');
		await press(page, 'Enter');
		expect(await noteText(page)).toBe(JAVA);
	});

	test('Enter in code keeps what is before the words, wherever the block is', async ({ page }) => {
		await openNewNote(page, 'x');
		for (const [before, after] of [
			['```js\n    a();¦\n```', '```js\n    a();\n    ¦\n```'],
			['```go\n\ta()¦\n```', '```go\n\ta()\n\t¦\n```'],
			['```\n    ¦\n```', '```\n\n    ¦\n```'],
			['```\n  a¦  b\n```', '```\n  a\n  ¦  b\n```'],
			['- a\n\n  ```js\n      b¦\n  ```', '- a\n\n  ```js\n      b\n      ¦\n  ```'],
			['```sh\n  > a¦\n```', '```sh\n  > a\n  ¦\n```'],
			// from its fences
			['```js¦\n```', '```js\n¦\n```'],
			['```\na\n```¦', '```\na\n```\n¦'],
			// not closed yet
			['```\n\ta¦', '```\n\ta\n\t¦']
		]) {
			await setNote(page, before);
			await press(page, 'Enter');
			await page.keyboard.type('¦');
			expect(await noteText(page), before).toBe(after);
		}
	});

	test('Tab and Shift Tab move the words, never the ">"', async ({ page }) => {
		await openNewNote(page, 'x');
		for (const [before, after, back] of [
			// one step as the block has it, or a tab; spaces where a tab isn't written
			['```js\n{\n    b\na¦\n```', '```js\n{\n    b\n    a¦\n```'],
			['```yaml\na¦\n```', '```yaml\n  a¦\n```'],
			['```py\na¦\n```', '```py\n    a¦\n```'],
			// the items of a list, and the numbers after them
			['> - a\n> - b¦', '> - a\n>   - b¦'],
			['- a\n- b¦', '- a\n  - b¦'],
			['1. a\n2. b¦\n3. c', '1. a\n  1. b¦\n2. c'],
			// a ">" of the code itself
			['```sh\n> a¦\n```', '```sh\n\t> a¦\n```']
		]) {
			await setNote(page, before);
			await press(page, 'Tab');
			expect(await noteText(page), before).toBe(after.replace('¦', ''));
			await press(page, 'Shift+Tab');
			expect(await noteText(page), `${before}, back`).toBe((back ?? before).replace('¦', ''));
		}
		// several lines at once, in one step
		const text = '```js\na\n\nb\n```\nc';
		await setNote(page, text.replace('\na', '\n¦a'));
		await press(page, 'Shift+ArrowDown', 'Shift+ArrowDown', 'Shift+End', 'Tab');
		expect(await noteText(page)).toBe('```js\n\ta\n\n\tb\n```\nc');
		await press(page, 'Control+z');
		expect(await noteText(page)).toBe(text);
	});
});
