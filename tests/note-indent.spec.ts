import { expect, test, type Page } from '@playwright/test';
import { markdownMode, noteText, openNewNote, setNote } from './helpers';

/* How far in the lines are written: Tab, Shift Tab and Enter in code, in callouts and in quotes (ui/notes/indent.ts). */

async function press(page: Page, ...keys: string[]) {
	for (const key of keys) await page.keyboard.press(key);
}

/** Where the ">" of each line of the callout being written is drawn, and where [words] are. */
function drawn(page: Page, words: string[]) {
	return page.evaluate((words) => {
		const place = (line: Element, word: string) => {
			const walk = document.createTreeWalker(line, NodeFilter.SHOW_TEXT);
			while (walk.nextNode()) {
				const i = walk.currentNode.textContent!.indexOf(word);
				if (i < 0) continue;
				const range = document.createRange();
				range.setStart(walk.currentNode, i);
				range.setEnd(walk.currentNode, i + 1);
				return range.getBoundingClientRect().x;
			}
			return null;
		};
		const lines = [...document.querySelectorAll('.cm-live-callout-written')];
		return {
			marks: lines.map((l) => Math.round(place(l, '>') ?? -1)),
			words: words.map((w) => lines.map((l) => place(l, w)).find((x) => x != null) ?? -1)
		};
	}, words);
}

const JAVA = [
	'> [!NOTE]', '> ```java', '> public static void main(String[] args) {', '> \tint var = 0;', '> \tvar x = 7;', '> \tx+y=10;', '> ', '> \treturn;', '> }', '> ```', '> '
].join('\n');

test.describe('Written further in', () => {
	for (const mode of ['Live', 'Markdown'] as const)
		test(`code in a callout, key by key: ${mode}`, async ({ page }) => {
			await openNewNote(page, 'x');
			if (mode === 'Markdown') await markdownMode(page);
			await setNote(page, '¦');
			await page.keyboard.type('> [!NOTE]');
			await press(page, 'Enter');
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

	test('the ">" of a callout being written are all at its edge, and a tab is as wide as out of it', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, `${JAVA.replace('x+y', '¦x+y')}words\n  > - item\n> $$\n> z^2\n> $$\n> last`);
		const { marks, words } = await drawn(page, ['public', 'int', 'return']);
		expect(marks).toHaveLength(16);
		expect(new Set(marks).size).toBe(1);
		expect(words[1]).toBeCloseTo(words[2], 1);
		const inCallout = words[1] - words[0];
		// without the space after the ">", the same
		await setNote(page, `${JAVA.replace('x+y', '¦x+y').replaceAll('> ', '>')}\n>last`);
		const tight = await drawn(page, ['public', 'int', 'return']);
		expect(new Set(tight.marks)).toEqual(new Set(marks));
		tight.words.forEach((x, i) => expect(Math.abs(x - words[i])).toBeLessThan(0.6));
		// out of a callout
		await setNote(page, 'a\n\n```java\npublic {\n\tint x;¦\n}\n```');
		const out = await page.evaluate(() => {
			const view = (document.querySelector('.cm-content') as unknown as { cmTile: { root: { view: import('@codemirror/view').EditorView } } }).cmTile.root.view;
			const x = (word: string) => view.coordsAtPos(view.state.doc.toString().indexOf(word), 1)!.left;
			return x('int') - x('public');
		});
		expect(out).toBeGreaterThan(20);
		expect(Math.abs(inCallout - out)).toBeLessThan(0.6);
	});

	test('Enter in code keeps what is before the words, wherever the block is', async ({ page }) => {
		await openNewNote(page, 'x');
		for (const [before, after] of [
			['```js\n    a();¦\n```', '```js\n    a();\n    ¦\n```'],
			['```go\n\ta()¦\n```', '```go\n\ta()\n\t¦\n```'],
			['```\n    ¦\n```', '```\n\n    ¦\n```'],
			['```\n  a¦  b\n```', '```\n  a\n  ¦  b\n```'],
			['> ```js\n>     a¦\n> ```', '> ```js\n>     a\n>     ¦\n> ```'],
			['> [!TIP] T\n> ```\n>   - a¦\n> ```', '> [!TIP] T\n> ```\n>   - a\n>   ¦\n> ```'],
			['- a\n\n  ```js\n      b¦\n  ```', '- a\n\n  ```js\n      b\n      ¦\n  ```'],
			['```sh\n  > a¦\n```', '```sh\n  > a\n  ¦\n```'],
			// written without the space after the ">"
			['>[!TIP] T\n>```java\n>\tint x;¦\n>```', '>[!TIP] T\n>```java\n>\tint x;\n> \t¦\n>```'],
			// from its fences
			['> ```js¦', '> ```js\n> ¦'],
			['> [!TIP] T\n> ```js¦\n> ```', '> [!TIP] T\n> ```js\n> ¦\n> ```'],
			['> ```\n> a\n> ```¦', '> ```\n> a\n> ```\n> ¦'],
			['```js¦\n```', '```js\n¦\n```'],
			['```\na\n```¦', '```\na\n```\n¦'],
			// not closed yet
			['> [!TIP] T\n> ```\n> \ta¦', '> [!TIP] T\n> ```\n> \ta\n> \t¦']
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
			['> [!TIP] T\n> ```js\n> a¦\n> ```', '> [!TIP] T\n> ```js\n> \ta¦\n> ```'],
			['> [!TIP] T\n> ```js\n> {\n>   b\n> a¦\n> ```', '> [!TIP] T\n> ```js\n> {\n>   b\n>   a¦\n> ```'],
			['```js\n{\n    b\na¦\n```', '```js\n{\n    b\n    a¦\n```'],
			['```yaml\na¦\n```', '```yaml\n  a¦\n```'],
			['```py\na¦\n```', '```py\n    a¦\n```'],
			// the items of a list, and the numbers after them
			['> [!TIP] T\n> - a\n> - b¦', '> [!TIP] T\n> - a\n>   - b¦'],
			['> - a\n> - b¦', '> - a\n>   - b¦'],
			['> [!TIP] T\n> 1. a\n> 2. b¦\n> 3. c', '> [!TIP] T\n> 1. a\n>   1. b¦\n> 2. c'],
			// a ">" of the code itself
			['> [!TIP] T\n> ```sh\n> > a¦\n> ```', '> [!TIP] T\n> ```sh\n> \t> a¦\n> ```'],
			['```sh\n> a¦\n```', '```sh\n\t> a¦\n```'],
			// one that was left away from the edge goes back to it
			['> [!TIP] T\n  > a¦', '> [!TIP] T\n>   a¦', '> [!TIP] T\n> a¦'],
			['> [!TIP] T¦\n> a', '> [!TIP] T¦\n> a']
		]) {
			await setNote(page, before);
			await press(page, 'Tab');
			expect(await noteText(page), before).toBe(after.replace('¦', ''));
			await press(page, 'Shift+Tab');
			expect(await noteText(page), `${before}, back`).toBe((back ?? before).replace('¦', ''));
		}
		// several lines at once, in one step
		const text = '> [!TIP] T\n> ```js\n> a\n> \n> b\n> ```\n> c';
		await setNote(page, text.replace('> a', '> ¦a'));
		await press(page, 'Shift+ArrowDown', 'Shift+ArrowDown', 'Shift+End', 'Tab');
		expect(await noteText(page)).toBe('> [!TIP] T\n> ```js\n> \ta\n> \n> \tb\n> ```\n> c');
		await press(page, 'Control+z');
		expect(await noteText(page)).toBe(text);
	});
});
