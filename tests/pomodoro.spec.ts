import { expect, test, type Page } from '@playwright/test';
import { POMODORO_ENABLED } from '../src/lib/ui/navigation';
import { start } from './helpers';

/** [words] come in the next seconds: a message goes by itself after a few. */
async function said(page: Page, words: string) {
	await expect(async () => {
		await page.clock.runFor(1000);
		await expect(page.getByText(words)).toBeVisible({ timeout: 200 });
	}).toPass();
}

test('the hidden Pomodoro is absent from paths and shortcuts and redirects old links', async ({ page }) => {
	test.skip(POMODORO_ENABLED);
	await start(page);
	await page.keyboard.press('g');
	await page.keyboard.press('f');
	await page.keyboard.press('Alt+l');
	await page.getByRole('combobox', { name: 'Folder path' }).fill('pomodoro');
	await expect(page.getByText('No matching folders')).toBeVisible();
	await expect(page).toHaveURL(/\/tasks/);
	await page.goto('/pomodoro');
	await expect(page).toHaveURL('/home');
});

test.describe('Pomodoro', () => {
	test.skip(!POMODORO_ENABLED, 'Timer temporarily disabled');
	test.beforeEach(async ({ page }) => {
		await page.clock.install({ time: new Date('2026-11-04T10:00:00') });
		await start(page);
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Pomodoro' }).click();
		await expect(page.getByRole('heading', { name: 'Pomodoro', level: 1 })).toBeVisible();
	});

	test('a focus, then its break: each end is said, and the sidebar shows what is left', async ({ page }) => {
		const timer = page.getByRole('timer');
		const row = page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Pomodoro' });
		await expect(timer).toContainText('25:00');
		await expect(timer).toContainText('Then a 5 min break');
		await page.getByRole('button', { name: 'Start' }).click();
		await expect(timer).toContainText('Break at 10:25 AM');
		await page.clock.runFor('01:00');
		await expect(timer).toContainText(/2[34]:\d\d/);
		await expect(row).toContainText(/2[34]:\d\d/);

		await page.clock.runFor('23:50');
		await said(page, 'Time for a break');
		await expect(timer).toContainText('Break');
		await expect(timer).toContainText(/04:\d\d/);
		await page.clock.runFor('04:50');
		await said(page, 'Break over');
		await expect(page.getByRole('button', { name: 'Start' })).toBeVisible();
		await expect(row).toHaveText('Pomodoro');
	});

	test('a preset at the top sets both lengths, kept; not while one goes; the sidebar has the colour of the phase', async ({ page }) => {
		const timer = page.getByRole('timer');
		const presets = page.getByRole('group', { name: 'Views' });
		await expect(presets.getByRole('button')).toHaveText(['15 / 3', '25 / 5', '50 / 10', '90 / 15']);
		await expect(presets.getByRole('button', { name: '25 min focus, 5 min break' })).toHaveAttribute('aria-pressed', 'true');
		await presets.getByRole('button', { name: '50 min focus, 10 min break' }).click();
		await expect(timer).toContainText('50:00');
		await expect(timer).toContainText('Then a 10 min break');
		await expect(presets.getByRole('button', { name: '50 min focus, 10 min break' })).toHaveAttribute('aria-pressed', 'true');
		await expect(presets.getByRole('button', { name: '25 min focus, 5 min break' })).toHaveAttribute('aria-pressed', 'false');
		// a length changed by hand is no preset
		await page.getByRole('button', { name: 'Longer break' }).click();
		await expect(presets.getByRole('button', { pressed: true })).toHaveCount(0);
		await presets.getByRole('button', { name: '50 min focus, 10 min break' }).click();
		await page.reload();
		await expect(timer).toContainText('50:00');

		const row = page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Pomodoro/ });
		await expect(row).not.toHaveClass(/focus/);
		await page.getByRole('button', { name: 'Start' }).click();
		await expect(presets.getByRole('button', { name: '15 min focus, 3 min break' })).toBeDisabled();
		await expect(row).toHaveClass(/focus/);
		await page.getByRole('button', { name: 'Skip to the break' }).click();
		await expect(row).toHaveClass(/break/);
		await page.getByRole('button', { name: 'Pause' }).click();
		await expect(row).toHaveClass(/held/);
		await page.getByRole('button', { name: 'Stop the pomodoro' }).click();
		await expect(presets.getByRole('button', { name: '15 min focus, 3 min break' })).toBeEnabled();
		await expect(row).not.toHaveClass(/focus|break/);
	});

	test('paused it holds, skipped it goes to the break without saying it, stopped it is over', async ({ page }) => {
		const timer = page.getByRole('timer');
		await page.getByRole('button', { name: 'Start' }).click();
		await page.clock.runFor('10:00');
		await page.getByRole('button', { name: 'Pause' }).click();
		await expect(timer).toContainText('Paused');
		const held = await timer.locator('.time').textContent();
		await page.clock.runFor('30:00');
		await expect(timer.locator('.time')).toHaveText(held!);

		await page.getByRole('button', { name: 'Resume' }).click();
		await page.getByRole('button', { name: 'Skip to the break' }).click();
		await expect(timer).toContainText(/0[45]:\d\d/);
		await expect(page.getByText('Time for a break')).toHaveCount(0);
		// held in the break and gone on: its focus isn't said again
		await page.getByRole('button', { name: 'Pause' }).click();
		await page.clock.runFor('02:00');
		await page.getByRole('button', { name: 'Resume' }).click();
		await expect(page.getByText('Time for a break')).toHaveCount(0);
		await page.getByRole('button', { name: 'Stop the pomodoro' }).click();
		await expect(page.getByRole('button', { name: 'Start' })).toBeVisible();
	});

	test('its lengths stay, and one that goes on does after a reload and in another tab', async ({ page, context }) => {
		const timer = page.getByRole('timer');
		await page.getByRole('button', { name: 'Longer focus' }).click();
		await expect(timer).toContainText('30:00');
		await page.getByRole('button', { name: 'Shorter break' }).click();
		await expect(timer).toContainText('Then a 4 min break');
		await page.reload();
		await expect(timer).toContainText('30:00');

		await page.getByRole('button', { name: 'Start' }).click();
		// the one going keeps the lengths it was started with
		await expect(page.getByRole('button', { name: 'Longer focus' })).toBeDisabled();
		await page.reload();
		await expect(page.getByRole('button', { name: 'Pause' })).toBeVisible();

		const other = await context.newPage();
		await other.clock.install({ time: new Date('2026-11-04T10:05:00') });
		await other.goto('/pomodoro');
		await expect(other.getByRole('button', { name: 'Pause' })).toBeVisible();
		await other.getByRole('button', { name: 'Stop the pomodoro' }).click();
		await expect(page.getByRole('button', { name: 'Start' })).toBeVisible();
	});
});
