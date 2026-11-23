import { expect, test } from '@playwright/test';
import { DRAFTS_KEY, textHash } from '../src/lib/ui/notes/draftJournal';
import { start } from './helpers';

/* What must never be lost, however the page goes. */

test.describe('Nothing written is lost', () => {
	test('the last keys typed in a note survive the tab closed at once', async ({ page, context }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await page.getByRole('button', { name: 'Edit', exact: true }).click();
		const editor = page.locator('.cm-content');
		await expect(editor).toBeVisible();
		await editor.click();
		await page.keyboard.press('Control+End');
		await page.keyboard.type('\nTyped just before closing', { delay: 0 });
		// closed well within the 350 ms the note waits after the last key
		await page.close();
		const again = await context.newPage();
		await again.goto('/notes');
		await again.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await expect(again.locator('.pane')).toContainText('Typed just before closing');
	});

	test('a draft written down as a tab went, whose save never landed, goes into its note at the next start', async ({ page }) => {
		await start(page);
		await page.keyboard.press('n');
		const add = page.getByRole('dialog', { name: 'Add' });
		await add.getByRole('radio', { name: 'Note' }).click();
		await add.getByLabel('Title').fill('Journal');
		await add.getByLabel('Text').fill('First line');
		await add.getByRole('button', { name: 'Save' }).click();
		await page.getByRole('article', { name: 'Journal' }).click();
		await expect(page.locator('.pane h1')).toHaveText('Journal');
		const id = page.url().split('/note/')[1].split('?')[0];
		// what the page writes down when it goes, as if its save never reached the database
		const draft = { title: 'Journal', body: 'First line\nThe keys of the last moment', baseTitle: 'Journal', baseBody: textHash('First line'), at: Date.now() };
		await page.evaluate(([key, value]) => localStorage.setItem(key, value), [DRAFTS_KEY, JSON.stringify({ [id]: draft })] as const);
		await page.reload();
		await expect(page.locator('.pane')).toContainText('The keys of the last moment');
		await expect.poll(() => page.evaluate((key) => localStorage.getItem(key), DRAFTS_KEY)).toBeNull();
		// and it stays: the database has it
		await page.reload();
		await expect(page.locator('.pane')).toContainText('The keys of the last moment');
	});

	test('a draft older than its note is let go, and never takes the place of what is there', async ({ page }) => {
		await start(page);
		await page.goto('/notes');
		await page.locator('[data-note]').filter({ hasText: 'Passport renewal' }).click();
		await expect(page.locator('.pane h1')).toBeVisible();
		const id = page.url().split('/note/')[1].split('?')[0];
		const draft = { title: 'Passport renewal', body: 'Something old', baseTitle: 'Passport renewal', baseBody: textHash('a text it no longer has'), at: 1 };
		await page.evaluate(([key, value]) => localStorage.setItem(key, value), [DRAFTS_KEY, JSON.stringify({ [id]: draft })] as const);
		await page.reload();
		await expect.poll(() => page.evaluate((key) => localStorage.getItem(key), DRAFTS_KEY)).toBeNull();
		await expect(page.locator('.pane')).not.toContainText('Something old');
	});
});
