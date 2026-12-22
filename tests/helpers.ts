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

/** Open one space's settings from the Spaces folder: on a phone they are behind its gear. */
export async function openSpace(page: Page, name: string) {
	await page.goto('/spaces');
	const card = page.getByRole('article', { name, exact: true });
	const phone = page.viewportSize()!.width <= 860;
	await page.getByRole('link', { name: phone ? `${name}: settings` : name, exact: true }).click();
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

/** Switches the main Tasks view from the view bar. */
export async function showTasksAs(page: Page, view: 'List' | 'Board' | 'Calendar' | 'Timeline') {
	await page.getByRole('group', { name: 'Task view' }).getByRole('button', { name: view }).click();
}

/** A new start with one note, "Field notes", with [body] under its title, open to be written in. */
export async function openNewNote(page: Page, body: string) {
	await start(page, false);
	const add = page.getByRole('dialog', { name: 'Add' });
	await expect(async () => {
		if (!(await add.isVisible())) await page.keyboard.press('n');
		await expect(add).toBeVisible({ timeout: 1_000 });
	}).toPass();
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('Field notes\n\n' + body);
	await add.getByRole('button', { name: 'Save' }).click();
	await expect(page.getByRole('article', { name: 'Field notes' })).toBeVisible();
	await unlockNote(page);
}

interface EditorView {
	state: { doc: { toString(): string; length: number } };
	focus(): void;
	dispatch(spec: object): void;
}
type EditorDom = HTMLElement & { cmTile: { root: { view: EditorView } } };

/** The open note's text as it is written, pictures' hashes as "#" and a letter: "a" for the first. */
export async function noteText(page: Page): Promise<string> {
	const text = await page.locator('.cm-content').evaluate((el) => (el as EditorDom).cmTile.root.view.state.doc.toString());
	const seen: string[] = [];
	return text.replace(/[0-9a-f]{64}/g, (h) => {
		if (!seen.includes(h)) seen.push(h);
		return '#' + String.fromCharCode(97 + seen.indexOf(h));
	});
}

/** The open note's text is [text], with the cursor where it has "¦" (its end without one), as if it had been written. */
export async function setNote(page: Page, text: string) {
	const at = text.indexOf('¦');
	const doc = at < 0 ? text : text.slice(0, at) + text.slice(at + 1);
	await page.locator('.cm-content').evaluate(
		(el, [doc, at]) => {
			const { view } = (el as EditorDom).cmTile.root;
			view.focus();
			view.dispatch({ changes: { from: 0, to: view.state.doc.length, insert: doc }, selection: { anchor: at } });
		},
		[doc, at < 0 ? doc.length : at] as const
	);
}

/** Pastes in the note's editor what another program copied: the text by its type ("text/plain"), or a PNG picture. */
export async function pasteIn(page: Page, copied: Record<string, string>, png?: number[]) {
	await page.locator('.cm-content').evaluate((el, [copied, png]) => {
		const clipboardData = new DataTransfer();
		for (const [type, text] of Object.entries(copied)) clipboardData.setData(type, text);
		if (png) clipboardData.items.add(new File([new Uint8Array(png)], 'p.png', { type: 'image/png' }));
		const paste = new ClipboardEvent('paste', { bubbles: true, cancelable: true });
		// given to the event as it is made, Firefox leaves it out
		Object.defineProperty(paste, 'clipboardData', { value: clipboardData });
		el.dispatchEvent(paste);
	}, [copied, png] as const);
}
