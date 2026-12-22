import { expect, test, type Page } from '@playwright/test';
import { lockNote, markdownMode, noteText, openNewNote, pasteIn, setNote } from './helpers';

/* The code blocks of a note: still while it scrolls, pasted with their indentation, coloured by their language. */

const paragraph = 'Some words that make a paragraph long enough to wrap over a few rows of the note, whatever the window, as a real note does. '.repeat(3);

/**
 * Scrolls the note down to its end, and up again, a turn of the wheel at a time. For each turn: how far the words in
 * the middle moved beyond it, and how far the page was pulled back.
 */
async function scrolled(page: Page): Promise<{ turns: number; jumps: number[]; pulls: number[] }> {
	return page.evaluate(async () => {
		const box = document.querySelector<HTMLElement>('[data-scroller]')!;
		const frames = () => new Promise<void>((done) => requestAnimationFrame(() => requestAnimationFrame(() => done())));
		const jumps: number[] = [];
		const pulls: number[] = [];
		let turns = 0;
		for (const by of [90, -90, 90]) {
			for (let k = 0; k < 400; k++) {
				const line = [...document.querySelectorAll('.cm-line')].find((l) => {
					const { top } = l.getBoundingClientRect();
					return top > 300 && top < innerHeight - 100 && l.textContent!.trim() !== '';
				});
				const from = box.scrollTop;
				const y = line?.getBoundingClientRect().top ?? 0;
				box.scrollTop += by;
				const went = box.scrollTop - from;
				if (went === 0) break;
				turns++;
				await frames();
				const pulled = box.scrollTop - from - went;
				if (Math.abs(pulled) > 1) pulls.push(Math.round(pulled));
				if (line?.isConnected) {
					const jump = line.getBoundingClientRect().top - (y - went);
					if (Math.abs(jump) > 2) jumps.push(Math.round(jump));
				}
			}
		}
		return { turns, jumps, pulls };
	});
}

test.describe('Code in a note', () => {
	const callout = '\n\n> [!TIP] Tips\n> words\n> | A | B |\n> | --- | --- |\n> | 1 | 2 |\n>\n> $$\n> x^2\n> $$';
	const text = Array.from({ length: 14 }, (_, i) => `## Section ${i}\n\n${paragraph}\n\n- **Item** ${i}, with a long line that goes on for a bit${i % 4 === 1 ? callout : ''}`).join('\n\n');
	const code = '```js\n' + Array.from({ length: 40 }, (_, i) => `const x${i} = ${i};`).join('\n') + '\n```';

	test('stays still while the note scrolls to a block at its end, and back', async ({ page }) => {
		await openNewNote(page, `${text}\n\n${code}`);
		await page.waitForTimeout(500);
		const free = await scrolled(page);
		expect(free.turns).toBeGreaterThan(60);
		expect(free).toMatchObject({ jumps: [], pulls: [] });
		// with the cursor left in the block, too
		await page.locator('.cm-live-code-body').last().click();
		await page.waitForTimeout(300);
		expect(await scrolled(page)).toMatchObject({ jumps: [], pulls: [] });
		// locked at its end, and scrolled up by hand: the callouts that come from above, never drawn whole before, have
		// another height than it was thought. The page is moved by as much, and the words stay where they are.
		await lockNote(page);
		expect(await scrolled(page)).toMatchObject({ jumps: [] });
	});

	test('keeps the indentation of what is pasted in it, wherever the cursor is', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '```py\ndef g():\n    ¦\n```');
		await pasteIn(page, { 'text/plain': 'if x:\n    return 1\nreturn 2' });
		expect(await noteText(page)).toBe('```py\ndef g():\n    if x:\n        return 1\n    return 2\n```');
		// copied from the middle of its first line
		await setNote(page, '```kt\n¦\n```');
		await pasteIn(page, { 'text/plain': 'fun a() {\n        b()\n    }' });
		expect(await noteText(page)).toBe('```kt\nfun a() {\n    b()\n}\n```');
		// tabs, and Windows' ends of the lines
		await setNote(page, '```go\n¦\n```');
		await pasteIn(page, { 'text/plain': 'if x {\r\n\ty()\r\n}' });
		expect(await noteText(page)).toBe('```go\nif x {\n\ty()\n}\n```');
		// in a callout each line is of it
		await setNote(page, '> [!NOTE] T\n> ```py\n>     ¦\n> ```');
		await pasteIn(page, { 'text/plain': 'if x:\n    y' });
		expect(await noteText(page)).toBe('> [!NOTE] T\n> ```py\n>     if x:\n>         y\n> ```');
		// one word goes where the cursor is
		await setNote(page, '```\na ¦b\n```');
		await pasteIn(page, { 'text/plain': '  c' });
		expect(await noteText(page)).toBe('```\na   cb\n```');
	});

	test('copied from an editor becomes a block in its language, in one step', async ({ page }) => {
		await openNewNote(page, 'x');
		const copied = { 'text/plain': 'def f(x):\n    if x:\n        return 1', 'vscode-editor-data': JSON.stringify({ version: 1, mode: 'python' }) };
		const block = '```python\ndef f(x):\n    if x:\n        return 1\n```';
		await setNote(page, 'Hello');
		await pasteIn(page, copied);
		expect((await noteText(page)).trimEnd()).toBe(`Hello\n\n${block}`);
		await page.keyboard.press('Control+z');
		expect(await noteText(page)).toBe('Hello');
		// in a block it is its lines only; in the middle of a sentence, words
		await setNote(page, '```\n¦\n```');
		await pasteIn(page, copied);
		expect(await noteText(page)).toBe(`\`\`\`\n${copied['text/plain']}\n\`\`\``);
		await setNote(page, 'one¦ two');
		await pasteIn(page, copied);
		expect(await noteText(page)).toBe(`one${copied['text/plain']} two`);
		// a page's words copied from an editor are Markdown already
		await setNote(page, '');
		await pasteIn(page, { 'text/plain': '# One\n\n- two', 'vscode-editor-data': JSON.stringify({ version: 1, mode: 'markdown' }) });
		expect(await noteText(page)).toBe('# One\n\n- two');
		await setNote(page, '');
		await pasteIn(page, { 'text/plain': 'one\ntwo' });
		expect(await noteText(page)).toBe('one\ntwo');
	});

	test('has the colours of its language: written, locked, as Markdown and in a callout', async ({ page }) => {
		const kotlin = '```kotlin\n// a comment\nval name: String = "words"\nfun f() = 42\n```';
		await openNewNote(page, `${kotlin}\n\n> [!TIP] In\n> \`\`\`python\n> def f():\n>     return "x"\n> \`\`\`\n\n\`\`\`nolanguage\nval x = "plain"\n\`\`\`\n\nEnd`);
		/** The colour of [word] where it is drawn. */
		const colour = (word: string, n = 0) =>
			page.evaluate(
				([word, n]) => {
					const walk = document.createTreeWalker(document.querySelector('.cm-content')!, NodeFilter.SHOW_TEXT);
					const found: string[] = [];
					for (let t = walk.nextNode(); t; t = walk.nextNode()) if (t.textContent!.includes(word as string)) found.push(getComputedStyle(t.parentElement!).color);
					return found[n as number] ?? null;
				},
				[word, n] as const
			);
		const check = async () => {
			await expect.poll(async () => (await colour('val')) !== (await colour('name'))).toBe(true);
			const [keyword, string, comment, number, plain] = [await colour('val'), await colour('"words"'), await colour('// a comment'), await colour('42'), await colour('name')];
			expect(new Set([keyword, string, comment, number, plain]).size).toBe(5);
			// the same looks in another language, in a callout
			await expect.poll(() => colour('return')).toBe(keyword);
			expect(await colour('"x"')).toBe(string);
			// a language nobody knows is plain, in one piece
			expect(await colour('val x = "plain"')).toBe(plain);
		};
		await check();
		await lockNote(page);
		await check();
		await page.getByRole('button', { name: 'Unlock to write' }).click();
		await markdownMode(page);
		await expect.poll(async () => (await colour('val')) !== (await colour('name'))).toBe(true);
	});

	test('takes its colours as its language is written, and none is asked for from the network', async ({ page }) => {
		const asked: string[] = [];
		page.on('request', (r) => asked.push(new URL(r.url()).host));
		await openNewNote(page, 'x');
		await setNote(page, '');
		await page.keyboard.type('```');
		await page.keyboard.type('sql');
		await page.keyboard.press('Enter');
		await page.keyboard.type('select name from notes');
		await expect(page.locator('.cm-line', { hasText: 'select name' }).locator('span', { hasText: /^select$/ })).not.toHaveCount(0);
		expect([...new Set(asked)]).toEqual(['localhost:4173']);
	});
});
