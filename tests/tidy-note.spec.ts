import { expect, test, type Page } from '@playwright/test';
import { markdownMode, start } from './helpers';

/* Tidy Markdown, in a note's menu: Gemini is never called, its answers are made here. */

/* eslint-disable @typescript-eslint/no-explicit-any */
const MESSY = ['Steps', '  - **(a)** $P < Q$', '     goes on', '    - **(b)** $P > Q$'];
const TIDY = ['Steps', '', '- **(a)** $P < Q$ goes on', '- **(b)** $P > Q$'];

async function open(page: Page, answer: () => string) {
	const asked: string[] = [];
	await page.route('https://generativelanguage.googleapis.com/**', async (route) => {
		const request = route.request();
		const headers = { 'Access-Control-Allow-Origin': '*', 'Content-Type': 'application/json' };
		if (request.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: { ...headers, 'Access-Control-Allow-Headers': '*', 'Access-Control-Allow-Methods': 'GET, POST' } });
		if (request.method() === 'GET') return route.fulfill({ status: 200, headers, body: '{}' });
		asked.push(request.postDataJSON().contents[0].parts[0].text);
		await route.fulfill({ status: 200, headers, body: JSON.stringify({ candidates: [{ finishReason: 'STOP', content: { parts: [{ text: JSON.stringify({ version: 1, markdown: answer() }) }] } }] }) });
	});
	await start(page);
	await page.goto('/notes');
	await page.locator('[data-note][aria-label="Passport renewal"]').click();
	await markdownMode(page);
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+a');
	await page.locator('.cm-content').evaluate((el, words) => {
		const view = (el as any).cmTile.root.view;
		view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: words }, selection: { anchor: words.length }, userEvent: 'input.paste' });
	}, MESSY.join('\n'));
	return asked;
}
const lines = (page: Page) => page.locator('.cm-line').allTextContents();
const more = (page: Page) => page.getByRole('button', { name: 'More', exact: true });
const item = (page: Page) => page.getByRole('menuitem', { name: 'Tidy Markdown' });

test('Tidy Markdown lays out the note in one step, and refuses an answer with other words', async ({ page }) => {
	let answer = TIDY.join('\n');
	const asked = await open(page, () => answer);
	const note = page.url();
	// AI off: not in the menu
	await more(page).click();
	await expect(page.getByRole('menuitem', { name: 'Rename' })).toBeVisible();
	await expect(item(page)).toHaveCount(0);
	await page.keyboard.press('Escape');
	await page.waitForTimeout(900);

	await page.goto('/profile');
	await page.getByRole('radiogroup', { name: 'AI' }).getByRole('radio', { name: 'Cloud' }).click();
	await page.goto(note);
	await more(page).click();
	await item(page).click();
	await expect(page.getByText('add your key in Profile → AI')).toBeVisible();
	expect(asked).toHaveLength(0);

	await page.goto('/profile');
	await page.getByLabel('Google AI Studio key').fill('AIza-test-key');
	await page.getByRole('button', { name: 'Save', exact: true }).click();
	await expect(page.getByText('Key saved on this computer')).toBeVisible();
	await page.goto(note);
	await more(page).click();
	await item(page).click();
	await expect(page.getByText('Markdown tidied')).toBeVisible();
	expect(await lines(page)).toEqual(TIDY);
	expect(asked).toEqual([MESSY.join('\n')]);
	await page.locator('.cm-content').focus();
	await page.keyboard.press('Control+z');
	expect(await lines(page)).toEqual(MESSY);

	answer = TIDY.join('\n').replace('P > Q', 'P < Q');
	await more(page).click();
	await item(page).click();
	await expect(page.getByText('The note stays as it was')).toBeVisible();
	expect(await lines(page)).toEqual(MESSY);
});
