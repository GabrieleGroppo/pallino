import { expect, test, type Page } from '@playwright/test';
import { PHONE_TASK_VIEWS_ENABLED } from '../src/lib/ui/navigation';
import { addTasks, showTasksAs, start, TODAY } from './helpers';

/**
 * Half past ten of the design's day, with a task going on, one to come and one that overlaps it, on a phone: the
 * timeline isn't on a computer for now (it has the calendar there, calendar.spec.ts).
 */
async function open(page: Page) {
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page, false);
	await addTasks(page, 'Thesis today at 10am ~1h30 !!!', 'Lunch today at 1pm ~1h', 'Call Luca today at 1:30pm ~15m', 'Water the plants today', 'Exam tomorrow at 9am ~2h');
	await expect(page.locator('[data-task]')).toHaveCount(5);
	await page.setViewportSize({ width: 390, height: 844 });
	await page.goto(`/tasks?view=timeline&today=${TODAY}`);
	await expect(page.locator('[data-ready="true"]')).toBeVisible();
}

test('while its other views are off, a phone shows Tasks as the list alone, and the board\'s and the timeline\'s addresses as it', async ({ page }) => {
	test.skip(PHONE_TASK_VIEWS_ENABLED);
	await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
	await start(page);
	await page.setViewportSize({ width: 390, height: 844 });
	await expect(page.locator('[data-task]').first()).toBeVisible();
	await expect(page.getByRole('group', { name: 'Task view' })).toHaveCount(0);
	// the filters stay at the end of their line
	const filters = (await page.getByRole('button', { name: 'Filters' }).boundingBox())!;
	expect(filters.x + filters.width).toBeGreaterThan(300);
	for (const view of ['board', 'timeline', 'calendar']) {
		await page.goto(`/tasks?view=${view}&today=${TODAY}`);
		await expect(page).toHaveTitle('Tasks · Pallino');
		await expect(page.locator('[data-task]').first()).toBeVisible();
		await expect(page.locator('[data-column]')).toHaveCount(0);
		await expect(page.getByRole('region', { name: 'Timeline', exact: true })).toHaveCount(0);
	}
	await page.goto(`/timeline?today=${TODAY}`);
	await expect(page).toHaveTitle('Tasks · Pallino');
});

test.describe('Timeline', () => {
	test.skip(!PHONE_TASK_VIEWS_ENABLED, "A phone's board and timeline temporarily disabled");
	test('a phone shows Tasks as a list, a board or the timeline; the timeline is of the space picked', async ({ page }) => {
		await page.clock.install({ time: new Date(`${TODAY}T10:30:00`) });
		await start(page);
		await page.setViewportSize({ width: 390, height: 844 });
		await expect(page.getByRole('group', { name: 'Task view' }).getByRole('button')).toHaveText(['List', 'Board', 'Timeline']);
		await showTasksAs(page, 'Timeline');
		await expect(page).toHaveURL(/\/tasks/);
		await expect(page).toHaveTitle('Timeline · Pallino');
		const line = page.getByRole('region', { name: 'Timeline', exact: true });
		await expect(line.getByText('Call the dentist')).toBeVisible();
		await expect(line.getByText('Submit Machine Learning assignment')).toBeVisible();
		// a space picked: its tasks; another's at a time stays on the line for the time it takes, faint and not ticked here
		await page.locator('[data-folder]').filter({ hasText: 'Personal' }).click();
		await expect(line.getByText('Call the dentist')).toBeVisible();
		await expect(line.locator('.block.elsewhere', { hasText: 'Submit Machine Learning assignment' })).toBeVisible();
		await expect(line.getByRole('button', { name: 'Complete “Submit Machine Learning assignment”' })).toHaveCount(0);
		// the eye: every space's day, kept after a reload
		await page.getByRole('button', { name: 'Show all spaces on Timeline' }).click();
		await expect(line.getByRole('button', { name: 'Complete “Submit Machine Learning assignment”' })).toBeVisible();
		await page.reload();
		await expect(page.getByRole('button', { name: 'Restore the selected folder' })).toHaveAttribute('aria-pressed', 'true');
		await page.getByRole('button', { name: 'Restore the selected folder' }).click();
		await expect(line.getByRole('button', { name: 'Complete “Submit Machine Learning assignment”' })).toHaveCount(0);
		await expect(line.getByText('Call the dentist')).toBeVisible();
		await showTasksAs(page, 'List');
		await expect(page).toHaveTitle('Tasks · Pallino');
		// /timeline (a bookmark, G D) is Tasks as the timeline
		await page.goto(`/timeline?today=${TODAY}`);
		await expect(page).toHaveURL(/\/tasks\?today=/);
		await expect(page).toHaveTitle('Timeline · Pallino');
	});

	test('the day from the top down: what goes on, the free time, what overlaps', async ({ page }) => {
		await open(page);
		await expect(page.getByRole('heading', { name: 'Today', level: 1 })).toBeVisible();
		await expect(page.getByText('Wed 4 Nov · 4 to do · 2 h 45 min planned')).toBeVisible();
		await expect(page.getByRole('region', { name: 'Anytime' }).getByRole('listitem')).toHaveText([/Water the plants/]);
		const line = page.getByRole('region', { name: 'Timeline', exact: true }).getByRole('listitem');
		await expect(line).toHaveText([/Thesis.*10:00 – 11:30 AM.*Now · 1 h left/s, /1 h 30 min free/, /Lunch.*1:00 – 2:00 PM/s, /Call Luca.*Overlaps/s]);
		// the thesis is over, and lunch to come: the line of now is between them
		await page.clock.runFor('01:31:00');
		await expect(line).toHaveText([/Thesis/, /12:0\d/, /free/, /Lunch/, /Call Luca/]);
	});

	test('a task is ticked with Undo, and stays in its place; another day has its own', async ({ page }) => {
		await open(page);
		const line = page.getByRole('region', { name: 'Timeline', exact: true });
		await line.getByRole('button', { name: 'Complete “Lunch”' }).click();
		await expect(line.getByRole('button', { name: 'Reopen “Lunch”' })).toBeVisible();
		await expect(page.getByText('3 to do, 1 done')).toBeVisible();
		await page.getByRole('button', { name: 'Undo' }).last().click();
		await expect(line.getByRole('button', { name: 'Complete “Lunch”' })).toBeVisible();

		await page.getByRole('button', { name: /^Thu 5 Nov, 1 to do/ }).click();
		await expect(page.getByRole('heading', { name: 'Tomorrow', level: 1 })).toBeVisible();
		await expect(line.getByRole('listitem')).toHaveText([/Exam/]);
		await page.getByRole('button', { name: /^Fri 6 Nov, 0 to do/ }).click();
		await expect(page.getByText('Nothing to do on this day.')).toBeVisible();
	});

	test('the week from Monday, the weeks around it and the month; a day gone by; Today goes back', async ({ page }) => {
		await open(page);
		const week = page.getByRole('group', { name: 'Week of Mon 2 Nov' });
		await expect(week.getByRole('button')).toHaveCount(7);
		await expect(week.getByRole('button', { name: 'Wed 4 Nov, 4 to do' })).toHaveAttribute('aria-pressed', 'true');
		// a day gone by: what was planned on it
		await week.getByRole('button', { name: /^Mon 2 Nov/ }).click();
		await expect(page.getByRole('heading', { name: 'Mon 2 Nov', level: 1 })).toBeVisible();
		await expect(page.getByText('Nothing to do on this day.')).toBeVisible();
		// the chips under the title: Today, Tomorrow, and a day before or after the one shown
		const days = page.getByRole('group', { name: 'Days' });
		await days.getByRole('button', { name: 'Today', exact: true }).click();
		await expect(page.getByRole('heading', { name: 'Today', level: 1 })).toBeVisible();
		await expect(days.getByRole('button', { name: 'Today', exact: true })).toHaveAttribute('aria-pressed', 'true');
		await days.getByRole('button', { name: 'Next day' }).click();
		await expect(page.getByRole('heading', { name: 'Tomorrow', level: 1 })).toBeVisible();
		await expect(days.getByRole('button', { name: 'Tomorrow', exact: true })).toHaveAttribute('aria-pressed', 'true');
		await days.getByRole('button', { name: 'Previous day' }).click();
		await expect(page.getByRole('heading', { name: 'Today', level: 1 })).toBeVisible();

		await page.getByRole('button', { name: 'Next week' }).click();
		await expect(page.getByRole('group', { name: 'Week of Mon 9 Nov' })).toBeVisible();
		await page.getByRole('button', { name: 'Previous week' }).click();
		await expect(week).toBeVisible();

		// the month stays open to look at another day, until the handle closes it
		await page.getByRole('button', { name: 'Show the month' }).click();
		const month = page.getByRole('group', { name: 'November 2026' });
		await expect(month.getByRole('button')).toHaveCount(42);
		await month.getByRole('button', { name: 'Thu 5 Nov, 1 to do' }).click();
		await expect(page.getByRole('heading', { name: 'Tomorrow', level: 1 })).toBeVisible();
		await page.getByRole('button', { name: 'Next month' }).click();
		await expect(page.getByRole('group', { name: 'December 2026' })).toBeVisible();
		await page.getByRole('button', { name: 'Show the week' }).click();
		await expect(page.getByRole('group', { name: 'Week of Mon 2 Nov' })).toBeVisible();
	});

	test("someone else's task is theirs: Timeline leaves it out, unless Profile shows it", async ({ page }) => {
		await open(page);
		await page.goto(`/tasks?today=${TODAY}`);
		await addTasks(page, 'Report today at 4pm @Anna');
		const line = page.getByRole('region', { name: 'Timeline', exact: true });
		await expect(line.getByRole('listitem').filter({ hasText: 'Lunch' })).toBeVisible();
		await expect(line.getByText('Report')).toHaveCount(0);
		await expect(page.getByText('Wed 4 Nov · 4 to do')).toBeVisible();

		await page.goto('/profile');
		await page.getByRole('checkbox', { name: 'Tasks assigned to others' }).check();
		// Tasks is still the timeline
		await page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: /^Tasks/ }).click();
		await expect(line.getByRole('listitem').filter({ hasText: 'Report' })).toBeVisible();
		await expect(page.getByText('Wed 4 Nov · 5 to do')).toBeVisible();
	});

	// the timeline isn't on a computer for now (it has the calendar there): its wide window is kept for when it is back
	test.skip('a wide window has the month, the task picked small under it, and the day beside them', async ({ page }) => {
		await open(page);
		const side = page.getByRole('complementary', { name: 'Calendar and task' });
		await expect(side.getByRole('group', { name: 'November 2026' }).getByRole('button')).toHaveCount(42);
		// the month is beside the day, not under the title
		await expect(page.getByRole('button', { name: 'Show the month' })).toHaveCount(0);
		await expect(side).toContainText('Click a task of the day');
		await page.getByRole('link', { name: /^Thesis/ }).click();
		await expect(page).toHaveURL(/\/tasks\?.*task=/);
		const detail = side.getByRole('article', { name: 'Thesis' });
		await expect(detail).toBeVisible();
		await expect(page.getByRole('link', { name: /^Thesis/ })).toHaveAttribute('aria-current', 'true');
		// another day: the task stays
		await side.getByRole('button', { name: /^Thu 5 Nov/ }).click();
		await expect(page.getByRole('heading', { name: 'Tomorrow', level: 1 })).toBeVisible();
		await expect(detail).toBeVisible();
		// small, the whole of it in Tasks: what it is, and what can be done to it at once
		await expect(detail.getByTitle('Priority')).toContainText('Urgent');
		await expect(detail.getByRole('link', { name: 'Show in the list' })).toHaveAttribute('href', /\/tasks\?.*task=.*view=list/);
		await detail.getByRole('button', { name: 'In progress' }).click();
		await expect(detail.getByRole('button', { name: 'Back to to-do' })).toBeVisible();
		// Esc lets it go
		await page.getByRole('region', { name: /^Plan of/ }).focus();
		await page.keyboard.press('Escape');
		await expect(detail).toBeHidden();
		await expect(page).not.toHaveURL(/task=/);
	});

	test('the task picked comes in front of the day, and the list leads to the timeline', async ({ page }) => {
		// no room for it beside the day: in front of it, a sheet from the bottom
		await open(page);
		await page.getByRole('link', { name: /^Thesis/ }).click();
		await expect(page).toHaveURL(/\/tasks\?.*task=/);
		const front = page.getByRole('dialog', { name: 'Thesis' });
		await expect(front.getByRole('article', { name: 'Thesis' })).toBeVisible();
		// Esc (the phone's Back) lets it go, and the day is still there
		await page.keyboard.press('Escape');
		await expect(front).toBeHidden();
		await expect(page).not.toHaveURL(/task=/);
		await expect(page.getByRole('region', { name: 'Timeline', exact: true })).toBeVisible();
		// the view bar returns to the timeline
		await page.setViewportSize({ width: 390, height: 844 });
		await page.goto(`/tasks?view=list&today=${TODAY}`);
		await showTasksAs(page, 'Timeline');
		await expect(page.getByRole('heading', { name: 'Today', level: 1 })).toBeVisible();
		// nothing wider than the screen
		expect(await page.evaluate(() => document.documentElement.scrollWidth)).toBeLessThanOrEqual(390);
	});
});
