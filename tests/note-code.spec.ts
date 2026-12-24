import { expect, test, type Page } from '@playwright/test';
import { lockNote, noteText, openNewNote, pasteIn, setNote } from './helpers';

/* The code blocks of a note: still while it scrolls, pasted with their indentation, and only words. */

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
	const quote = '\n\n> [!TIP] Tips\n> words\n> | A | B |\n>\n> x^2';
	const text = Array.from({ length: 14 }, (_, i) => `## Section ${i}\n\n${paragraph}\n\n- **Item** ${i}, with a long line that goes on for a bit${i % 4 === 1 ? quote : ''}`).join('\n\n');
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
		// locked at its end, and scrolled up by hand: the page may be moved, and the words stay where they are
		await lockNote(page);
		expect(await scrolled(page)).toMatchObject({ jumps: [] });
	});

	test('takes what is pasted in it as it was copied, tabs and all', async ({ page }) => {
		await openNewNote(page, 'x');
		await setNote(page, '```go\n¦\n```');
		await pasteIn(page, { 'text/plain': 'if x {\r\n\ty()\r\n}\n\n# not a title' });
		expect(await noteText(page)).toBe('```go\nif x {\n\ty()\n}\n\n# not a title\n```');
		// one word goes where the cursor is
		await setNote(page, '```\na ¦b\n```');
		await pasteIn(page, { 'text/plain': '  c' });
		expect(await noteText(page)).toBe('```\na   cb\n```');
	});

	test('is copied by its button, and what is in it is never drawn', async ({ page, context, browserName }) => {
		test.skip(browserName !== 'chromium', 'only Chromium lets a page read what was copied');
		await context.grantPermissions(['clipboard-read', 'clipboard-write']);
		await openNewNote(page, 'x');
		const body = '# no title\n- [ ] no box\n**plain** `too`';
		await setNote(page, `¦Start\n\n\`\`\`md\n${body}\n\`\`\`\n\nEnd`);
		await expect(page.locator('.cm-live-bold, .cm-live-box, .cm-live-in-h1')).toHaveCount(0);
		await page.getByRole('button', { name: /^Copy/ }).click();
		await expect.poll(() => page.evaluate(() => navigator.clipboard.readText())).toBe(body);
	});
});
