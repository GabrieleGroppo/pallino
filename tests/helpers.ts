import { existsSync } from 'node:fs';
import { join } from 'node:path';
import { execFileSync } from 'node:child_process';
import { expect, type Page } from '@playwright/test';

/** The design's day: Wednesday 4 November 2026. */
export const TODAY = '2026-11-04';

/** A new start in this browser context: the welcome, then the demo (or nothing). */
export async function start(page: Page, demo = true) {
	await page.goto(`/tasks?today=${TODAY}`);
	await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeVisible();
	await page.getByLabel('First name').fill('Gabriele');
	await page.getByLabel('Last name').fill('Groppo');
	await page.getByRole('button', { name: demo ? 'Start with the demo' : 'Start empty' }).click();
	await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeHidden();
	await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
}

/**
 * The dataset of docs/WEB.md §2 (10,000 tasks, 2,000 notes), made once; with it, the heavy notes alone, and the same
 * tasks with 3,000 long notes (realistic, about 15 MB of text).
 */
export function datasetPath(name: 'dataset' | 'heavy-notes' | 'realistic' = 'dataset'): string {
	const dir = join(process.cwd(), 'tests', '.cache');
	const path = join(dir, `${name}.json`);
	if (!existsSync(path)) execFileSync('node', ['scripts/gen-dataset.mjs', join(dir, 'dataset.json')], { stdio: 'inherit' });
	return path;
}

/** Writes [texts] as tasks on Add (N), each added with Enter, then closes Add. */
export async function addTasks(page: Page, ...texts: string[]) {
	const add = page.getByRole('dialog', { name: 'Add' });
	// N does nothing until the page has started: pressed again until Add is there
	await expect(async () => {
		if (!(await add.isVisible())) await page.keyboard.press('n');
		await expect(add).toBeVisible({ timeout: 1_000 });
	}).toPass();
	await add.getByRole('radio', { name: 'Task' }).click();
	const field = add.getByRole('textbox', { name: 'Task' });
	for (const text of texts) {
		await field.fill(text);
		await field.press('Enter');
		await expect(field).toHaveValue('');
		await expect(add.getByRole('status')).toContainText('Added to');
	}
	await add.getByRole('button', { name: 'Close' }).click();
	await expect(add).toBeHidden();
}

/** Imports [file] from Profile, as a user would: it is added to what is there (the phone's Import). */
export async function restoreBackup(page: Page, file: string) {
	await page.goto('/profile');
	const chooser = page.waitForEvent('filechooser');
	await page.getByRole('button', { name: 'Import a backup…' }).click();
	await (await chooser).setFiles(file);
	await page.getByRole('button', { name: 'Import', exact: true }).click();
	await expect(page.getByText(/Added \d+ tasks/)).toBeVisible({ timeout: 60_000 });
}

/** The theme Fireworks (Profile): the spaces' colours on the frame and the headers, which start grey. Leaves the page on Profile. */
export async function fireworks(page: Page) {
	await page.goto('/profile');
	await page.getByRole('radiogroup', { name: 'Theme' }).getByRole('radio', { name: 'Fireworks' }).click();
	await expect(page.locator('html')).toHaveAttribute('data-colour', 'extra');
}

/** The card of a space in Spaces, opened. */
export async function openSpace(page: Page, name: string) {
	await page.goto('/spaces');
	const card = page.getByRole('article', { name, exact: true });
	const head = card.getByRole('button', { name: new RegExp(`^${name}`) });
	await expect(head).toBeVisible();
	if ((await head.getAttribute('aria-expanded')) !== 'true') await head.click();
	await expect(card.getByLabel('Space name')).toBeVisible();
	return card;
}

/** The note open on the page, shown: unlocked or locked. */
const noteLock = (page: Page) => page.getByRole('button', { name: /^(Unlock to write|Lock: read only)$/ });

/**
 * The open note to be written in (since the phone's 0.22 a note opens written, Live, unless it was locked):
 * unlocked, its text there.
 */
export async function unlockNote(page: Page) {
	await expect(noteLock(page)).toBeVisible();
	const unlock = page.getByRole('button', { name: 'Unlock to write' });
	if (await unlock.isVisible()) await unlock.click();
	await expect(page.locator('.cm-content')).toBeVisible();
}

/** The open note locked: only read, in the same editor (.preview), which can't be written in. */
export async function lockNote(page: Page) {
	await page.getByRole('button', { name: 'Lock: read only' }).click();
	await expect(page.getByRole('button', { name: 'Unlock to write' })).toBeVisible();
	await expect(page.locator('.cm-content')).toHaveAttribute('contenteditable', 'false');
}

/** The open note written as Markdown, its marks as they are written (⋯ → Markdown): kept for it in this browser. */
export async function markdownMode(page: Page) {
	await expect(noteLock(page)).toBeVisible();
	await page.getByRole('button', { name: 'More', exact: true }).click();
	await page.getByRole('menuitemradio', { name: /^Markdown/ }).click();
	await expect(page.locator('.cm-content')).toBeVisible();
}

/** Tasks shown as [view], from the ⋯ of its header (on a computer: the views not shown are there). */
export async function showTasksAs(page: Page, view: 'List' | 'Board' | 'Calendar') {
	await page.getByRole('button', { name: 'Tasks menu' }).click();
	await page.getByRole('menuitem', { name: `Show as a ${view.toLowerCase()}` }).click();
}
