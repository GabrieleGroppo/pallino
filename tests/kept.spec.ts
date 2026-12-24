import { expect, test } from '@playwright/test';
import { readFileSync } from 'node:fs';
import { noteRow, noteText, start, TODAY } from './helpers';

/*
 * What the pages no longer have stays in the data: a note put away, a template and a rich text come in from a backup,
 * are read and written as any note, and go out as they came.
 */

const RICH = `# Physics
| Quantity | Unit |
| :-- | --: |
| force | $kg \\cdot m / s^2$ |

$$
E = mc^2
$$

\`\`\`mermaid
graph TD; A-->B
\`\`\`

> [!note] keep me
> ==marked==, <u>under</u>, ~~gone~~ and a footnote[^1]

[^1]: with   spaces

&nbsp;<!-- hidden --> [[Other note]] #study`;

const note = (id: string, title: string, body: string, more: object = {}) => ({ id, space: 'sp', title, body, pinned: false, tags: [], projectId: null, type: 'note', archived: false, ...more });
const NOTES = [
	note('n1', 'Physics', RICH, { tags: ['study'], pinned: true }),
	note('n2', 'Meeting', 'Started @datetime on @date\n- [ ] Minutes', { type: 'template' }),
	note('n3', 'Old budget', 'The totals of last year.', { archived: true }),
	note('n4', 'Old form', 'Name:\n\nDate: @date', { type: 'template', archived: true })
];
const BACKUP = { format: 'pallino-backup', version: 5, spaces: [{ id: 'sp', name: 'Lab', palette: 3, people: [] }], projects: [], notes: NOTES, tasks: [] };

test('a template, a note put away and a rich text are notes as the others, and go out of here as they came', async ({ page }) => {
	await start(page, false);
	await page.goto('/profile');
	const chooser = page.waitForEvent('filechooser');
	await page.getByRole('button', { name: 'Import a backup…' }).click();
	await (await chooser).setFiles({ name: 'backup.json', mimeType: 'application/json', buffer: Buffer.from(JSON.stringify(BACKUP)) });
	await page.getByRole('button', { name: 'Import', exact: true }).click();
	await expect(page.getByText(/Added 0 tasks and 4 notes/)).toBeVisible();

	// all among the notes, counted and found
	await page.goto(`/notes?today=${TODAY}`);
	for (const n of NOTES) await expect(noteRow(page, n.title)).toBeVisible();
	await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^All spaces/ })).toContainText('4');
	await page.keyboard.press('/');
	await page.keyboard.type('minutes');
	await expect(page.getByRole('list', { name: 'Notes found' }).getByText('Meeting')).toBeVisible();
	await page.keyboard.press('Escape');
	await page.keyboard.press('Escape');

	// written as any note: a template's "@date" stays as it is
	await noteRow(page, 'Meeting').click();
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+End');
	await page.keyboard.type('!');
	expect(await noteText(page)).toBe('Started @datetime on @date\n- [ ] Minutes!');
	// the rich one only opened, and left
	await page.goto(`/notes?today=${TODAY}`);
	await noteRow(page, 'Physics').click();
	await expect(page.getByRole('article', { name: 'Physics' })).toBeVisible();
	await page.locator('.cm-content').click();
	await page.goto(`/notes?today=${TODAY}`);
	await expect(noteRow(page, 'Physics')).toBeVisible();

	await page.goto('/profile');
	const saved = page.waitForEvent('download');
	await page.getByRole('button', { name: 'Save a backup' }).click();
	const out = JSON.parse(readFileSync(await (await saved).path(), 'utf8')) as { notes: typeof NOTES };
	const kept = (n: (typeof NOTES)[number]) => ({ title: n.title, body: n.body, pinned: n.pinned, tags: n.tags, type: n.type, archived: n.archived });
	expect(out.notes.map(kept).sort((a, b) => a.title.localeCompare(b.title))).toEqual(
		NOTES.map((n) => kept(n.id === 'n2' ? { ...n, body: `${n.body}!` } : n)).sort((a, b) => a.title.localeCompare(b.title))
	);
});
