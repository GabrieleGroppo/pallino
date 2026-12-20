import { expect, test, type Page } from '@playwright/test';
import { CALENDAR_ENABLED } from '../src/lib/ui/navigation';
import { addTasks, showTasksAs, start, TODAY } from './helpers';

/** Half past ten of the design's day (Wednesday 4 November 2026), on a computer: Tasks as the calendar. */
async function open(page: Page) {
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page, false);
	await addTasks(
		page,
		'Thesis today at 10am ~1h30 !!!',
		'Lunch today at 1pm ~1h',
		'Water the plants today',
		'Exam tomorrow at 9am ~2h',
		'Gym 9/11 at 7pm ~1h every week',
		'Report 10/11 by 12/11'
	);
	await showTasksAs(page, 'Calendar');
	await expect(page.locator('[data-ready="true"]')).toBeVisible();
}

const day = (page: Page, label: string) => page.getByRole('gridcell', { name: label, exact: true });

test('while the calendar is off, a computer shows Tasks as a list or a board, and the calendar\'s addresses as the list', async ({ page }) => {
	test.skip(CALENDAR_ENABLED);
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page, false);
	const views = page.getByRole('group', { name: 'Task view' });
	await expect(views.getByRole('button')).toHaveText(['List', 'Board']);
	for (const view of ['calendar', 'timeline']) {
		await page.goto(`/tasks?view=${view}&today=${TODAY}`);
		await expect(page).toHaveTitle('Tasks · Pallino');
		await expect(views.getByRole('button', { name: 'List' })).toHaveAttribute('aria-pressed', 'true');
		await expect(page.getByRole('grid', { name: 'Month' })).toHaveCount(0);
	}
	// V goes from the list to the board and back, never to a calendar
	await page.keyboard.press('v');
	await expect(views.getByRole('button', { name: 'Board' })).toHaveAttribute('aria-pressed', 'true');
	await page.keyboard.press('v');
	await expect(views.getByRole('button', { name: 'List' })).toHaveAttribute('aria-pressed', 'true');
});

test.describe('Calendar', () => {
	test.skip(!CALENDAR_ENABLED, 'Calendar temporarily disabled');
	test('a computer shows Tasks as a list, a board or a calendar, the header as tall in each', async ({ page }) => {
		await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
		await start(page, false);
		const views = page.getByRole('group', { name: 'Task view' });
		await expect(views.getByRole('button')).toHaveText(['List', 'Board', 'Calendar']);
		const head = page.locator('header.task-header');
		const height = (await head.boundingBox())!.height;
		await showTasksAs(page, 'Calendar');
		await expect(page).toHaveTitle('Calendar · Pallino');
		await expect(page.getByRole('heading', { name: 'November 2026', level: 1 })).toBeVisible();
		// the row under the title has the two calendars only
		await expect(page.getByRole('group', { name: 'Calendar range' }).getByRole('button')).toHaveText(['Month', 'Week']);
		expect(Math.abs((await head.boundingBox())!.height - height)).toBeLessThanOrEqual(1);
		// the timeline's address (a bookmark, G D) is the calendar on a computer
		await page.goto(`/timeline?today=${TODAY}`);
		await expect(page).toHaveTitle('Calendar · Pallino');
		// V goes on to the list
		await page.keyboard.press('v');
		await expect(page).not.toHaveTitle('Calendar · Pallino');
		await expect(page.locator('[data-column]')).toHaveCount(0);
		await expect(views.getByRole('button', { name: 'List' })).toHaveAttribute('aria-pressed', 'true');
	});

	test('the month: each task on its day, the days it repeats on and the day it is due by', async ({ page }) => {
		await open(page);
		// each day a task repeats on is one more to do
		await expect(page.getByText('9 to do', { exact: true })).toBeVisible();
		// the whole day first, then by the hour
		await expect(day(page, 'Wed 4 Nov').locator('.item')).toHaveText([/Water the plants/, /10am\s*Thesis/, /1pm\s*Lunch/]);
		await expect(day(page, 'Thu 5 Nov').getByRole('button', { name: /^Exam, 9:00 AM/ })).toBeVisible();
		// a weekly task on its day, then on the Mondays after it
		await expect(day(page, 'Mon 9 Nov').getByRole('button', { name: /^Gym, 7:00 PM$/ })).toBeVisible();
		await expect(day(page, 'Mon 16 Nov').getByRole('button', { name: /^Gym, 7:00 PM, repeats$/ })).toBeVisible();
		await expect(day(page, 'Mon 2 Nov').getByRole('button', { name: /^Gym/ })).toHaveCount(0);
		// due by Thursday 12
		await expect(day(page, 'Thu 12 Nov').getByRole('button', { name: /^Due: Report/ })).toBeVisible();
		// the arrows beside the title go a month at a time
		await page.getByRole('button', { name: 'Next month' }).click();
		await expect(page.getByRole('heading', { name: 'December 2026', level: 1 })).toBeVisible();
		await expect(day(page, 'Mon 7 Dec').getByRole('button', { name: /^Gym/ })).toBeVisible();
		await page.keyboard.press('t');
		await expect(page.getByRole('heading', { name: 'November 2026', level: 1 })).toBeVisible();
	});

	test('a task clicked opens in the centre dialog; Esc lets it go', async ({ page }) => {
		await open(page);
		const thesis = day(page, 'Wed 4 Nov').getByRole('button', { name: /^Thesis/ });
		await thesis.click();
		await expect(page).toHaveURL(/task=/);
		await expect(page.getByRole('dialog', { name: 'Thesis' }).getByRole('article', { name: 'Thesis' })).toBeVisible();
		await expect(thesis).toHaveAttribute('aria-pressed', 'true');
		await page.keyboard.press('Escape');
		await expect(page.getByRole('dialog', { name: 'Thesis' })).toHaveCount(0);
		await expect(page).not.toHaveURL(/task=/);
	});

	test('a task dragged to another day is moved there, with Undo', async ({ page }) => {
		await open(page);
		await day(page, 'Thu 5 Nov').getByRole('button', { name: /^Exam/ }).dragTo(day(page, 'Sat 7 Nov'));
		await expect(day(page, 'Sat 7 Nov').getByRole('button', { name: /^Exam, 9:00 AM/ })).toBeVisible();
		await expect(day(page, 'Thu 5 Nov').getByRole('button', { name: /^Exam/ })).toHaveCount(0);
		await expect(page.getByText('Moved “Exam” to Sat 7 Nov')).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).last().click();
		await expect(day(page, 'Thu 5 Nov').getByRole('button', { name: /^Exam/ })).toBeVisible();
		// a day it only repeats on is not dragged: the task is on its own day
		await expect(day(page, 'Mon 16 Nov').getByRole('button', { name: /^Gym/ })).toHaveAttribute('draggable', 'false');
	});

	test('a click on an empty day writes a task on it in Add', async ({ page }) => {
		await open(page);
		await day(page, 'Fri 13 Nov').click({ position: { x: 60, y: 70 } });
		const add = page.getByRole('dialog', { name: 'Add' });
		await expect(add).toBeVisible();
		await expect(add.getByRole('textbox', { name: 'Task' })).toHaveValue('13/11 ');
		await add.getByRole('textbox', { name: 'Task' }).pressSequentially('Pay the bill');
		await add.getByRole('textbox', { name: 'Task' }).press('Enter');
		await expect(add.getByRole('status')).toContainText('Added to');
		await add.getByRole('button', { name: 'Close' }).click();
		await expect(day(page, 'Fri 13 Nov').getByRole('button', { name: /^Pay the bill/ })).toBeVisible();
	});

	test('the week by the hour: a task dragged to another hour, a click on an empty one writes a task there', async ({ page }) => {
		await open(page);
		await page.getByRole('group', { name: 'Calendar range' }).getByRole('button', { name: 'Week' }).click();
		await expect(page.getByText('Mon 2 Nov – Sun 8 Nov · 4 to do')).toBeVisible();
		// kept after a reload
		await page.reload();
		await expect(page.getByRole('group', { name: 'Calendar range' }).getByRole('button', { name: 'Week' })).toHaveAttribute('aria-pressed', 'true');
		const cols = page.locator('.col');
		await expect(cols).toHaveCount(7);
		// what has no time is at the top of its day
		await expect(page.locator('.cell').nth(2).getByRole('button', { name: /^Water the plants/ })).toBeVisible();
		// Lunch, Wednesday at 1 PM, to Friday at 9 AM (a block is grabbed by its middle: half an hour up)
		const lunch = cols.nth(2).getByRole('button', { name: /^Lunch/ });
		await lunch.dragTo(cols.nth(4), { targetPosition: { x: 40, y: 9 * 48 + 24 } });
		await expect(page.getByText('Moved “Lunch” to Fri 6 Nov, 9:00 AM')).toBeVisible();
		await expect(cols.nth(4).getByRole('button', { name: /^Lunch, 9:00 AM – 10:00 AM/ })).toBeVisible();
		// to the top: no time
		await cols.nth(4).getByRole('button', { name: /^Lunch/ }).dragTo(page.locator('.cell').nth(4));
		await expect(page.locator('.cell').nth(4).getByRole('button', { name: /^Lunch$/ })).toBeVisible();
		// an empty hour: Tuesday at 11 AM
		await cols.nth(1).click({ position: { x: 40, y: 11 * 48 + 5 } });
		await expect(page.getByRole('dialog', { name: 'Add' }).getByRole('textbox', { name: 'Task' })).toHaveValue('3/11/2026 at 11:00 ');
		await page.keyboard.press('Escape');
		// the week before, with the arrows
		await page.getByRole('button', { name: 'Previous week' }).click();
		await expect(page.getByText('Mon 26 Oct – Sun 1 Nov · Nothing to do')).toBeVisible();
	});
});
