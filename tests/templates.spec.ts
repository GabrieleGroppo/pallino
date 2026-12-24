import { expect, test } from '@playwright/test';
import { lockNote, noteRow, noteText, start, TODAY } from './helpers';

/* Templates, as on the phone: written on their own page, used from it or from their text, and "@" and their name. */

test('a template is written, makes notes of its own, and "@" and its name put its text in a note, with the day', async ({ page }) => {
	await start(page);
	await page.goto(`/templates?today=${TODAY}`);
	await expect(page.getByText(/^No templates yet/)).toBeVisible();
	await page.getByRole('button', { name: 'New template' }).click();
	await page.locator('.cm-content').click();
	await page.keyboard.type('# Standup\n- [ ] Done on @date');
	// named after its text, as any note: what is typed after "@"
	await expect(page.getByText('Write @standup in a note to put this text in it.')).toBeVisible();
	await lockNote(page);
	// the template keeps "@date" as it is written
	expect(await noteText(page)).toBe('# Standup\n- [ ] Done on @date');

	await page.getByRole('button', { name: 'New note from it' }).click();
	await expect(page.getByText('Note created from template')).toBeVisible();
	await expect(page.getByText(/in a note to put this text/)).toHaveCount(0);
	await expect(page.locator('.cm-content')).toHaveAttribute('contenteditable', 'true');
	expect(await noteText(page)).toMatch(/^# Standup\n- \[ \] Done on \d{4}-\d{2}-\d{2}$/);

	// from its page too, and it is no note among the notes
	await page.goto(`/templates?today=${TODAY}`);
	await expect(page.locator('[data-note]')).toHaveCount(1);
	await page.getByRole('button', { name: 'Use it' }).click();
	await expect(page.getByRole('button', { name: /^Linked tasks/ })).toBeVisible();
	await page.goto(`/notes?today=${TODAY}`);
	await expect(noteRow(page, 'Standup')).toHaveCount(2);

	await noteRow(page, 'Passport renewal').click();
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+End');
	await page.keyboard.type('\n@stan');
	const bar = page.getByRole('toolbar', { name: 'Shortcuts' });
	await bar.getByRole('button', { name: '@standup' }).click();
	expect(await noteText(page)).toMatch(/- \[ \] Done on \d{4}-\d{2}-\d{2}/);
	expect(await noteText(page)).not.toContain('@stan');
	// and the dates on their own
	await page.keyboard.press('Control+End');
	await page.keyboard.type(' @dateti');
	await bar.getByRole('button', { name: '@datetime' }).click();
	expect(await noteText(page)).toMatch(/\d{4}-\d{2}-\d{2} \d{2}:\d{2}/);
});
