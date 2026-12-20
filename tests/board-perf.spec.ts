import { mkdirSync, writeFileSync } from 'node:fs';
import { expect, test, type Page } from '@playwright/test';
import { TODAY, datasetPath, restoreBackup, start } from './helpers';

/*
 * The board on the dataset of 10,000 tasks (docs/WEB.md, Misure). What is clicked answers within 100 ms, as the list's
 * filters; a card dropped within 200 ms, its write to the database (in its worker) and the 10,000 tasks read back
 * included. The list draws the 15 rows seen; the board draws its columns' first cards from scratch: its long tasks may
 * reach 70 ms with the CPU slowed 4× (about 15 ms at full speed), a key and more cards none over 50. Chromium with the
 * CPU slowed 4× (PERF_CPU_SLOWDOWN), Firefox at full speed, its frames measured. The measures go to
 * test-results/perf-board-<browser>.json; the long tasks, with when they came after the action, to the output.
 */

declare global {
	interface Window {
		__long: { start: number; duration: number }[];
	}
}

async function observe(page: Page) {
	await page.addInitScript(() => {
		window.__long = [];
		try {
			new PerformanceObserver((list) => {
				for (const e of list.getEntries()) window.__long.push({ start: e.startTime, duration: e.duration });
			}).observe({ type: 'longtask', buffered: true });
		} catch {
			// Firefox: no long tasks; frames are measured
		}
	});
}

/** Watches the frames and the long tasks while [action] runs: the longest of each, in ms. */
async function during(page: Page, action: () => Promise<void>) {
	const since = await page.evaluate(() => {
		const w = window as unknown as { __frames: number[]; __watch: boolean };
		w.__frames = [];
		w.__watch = true;
		let last = performance.now();
		const tick = (t: number) => {
			w.__frames.push(t - last);
			last = t;
			if (w.__watch) requestAnimationFrame(tick);
		};
		requestAnimationFrame(tick);
		return performance.now();
	});
	await action();
	await page.waitForTimeout(300);
	const r = await page.evaluate((t) => {
		const w = window as unknown as { __frames: number[]; __watch: boolean };
		w.__watch = false;
		const long = window.__long.filter((l) => l.start >= t);
		return {
			frame: Math.round(Math.max(0, ...w.__frames.slice(1))),
			longTask: Math.round(Math.max(0, ...long.map((l) => l.duration))),
			when: long.map((l) => `+${Math.round(l.start - t)}: ${Math.round(l.duration)}`).join(', ')
		};
	}, since);
	if (r.when) console.log('  long tasks (ms after the action: length):', r.when);
	return r;
}

/** Clicks the button [name] in [within] (a selector) and waits, a frame at a time, until [done] is in the page: how long that took. */
async function clickUntil(page: Page, within: string, name: string, done: string) {
	return page.evaluate(
		async ({ within, name, done }) => {
			const box = document.querySelector(within)!;
			const button = [...box.querySelectorAll('button')].find((b) => b.textContent?.trim() === name)!;
			const t0 = performance.now();
			button.click();
			while (!document.querySelector(done)) await new Promise((r) => requestAnimationFrame(r));
			return Math.round(performance.now() - t0);
		},
		{ within, name, done }
	);
}

test('the board of 10,000 tasks @perf', async ({ page, browserName }, info) => {
	test.setTimeout(300_000);
	await observe(page);
	await start(page, false);
	await restoreBackup(page, datasetPath());
	await page.goto(`/tasks?today=${TODAY}`);
	await expect(page.locator('.scroller[data-ready="true"] [data-task]').first()).toBeVisible({ timeout: 30_000 });

	const slowdown = Number(process.env.PERF_CPU_SLOWDOWN ?? 4);
	if (browserName === 'chromium' && slowdown > 1) {
		const cdp = await page.context().newCDPSession(page);
		await cdp.send('Emulation.setCPUThrottlingRate', { rate: slowdown });
	}
	await page.waitForTimeout(500);
	const measures: Record<string, number> = {};

	// 1. from the list to the board (by status: every task, the completed ones too)
	let ms = 0;
	let watched = await during(page, async () => {
		await page.getByRole('button', { name: 'Tasks menu' }).click();
		ms = await clickUntil(page, '[role="menu"]', 'Show as a board', '[data-column="Todo"] [data-task]');
	});
	Object.assign(measures, { toBoardMs: ms, toBoardFrameMs: watched.frame, toBoardLongTaskMs: watched.longTask });

	// 2. other columns: each way of grouping, one after the other
	const groups: [string, string][] = [
		['Date', 'none'],
		['Priority', 'p1'],
		['Project', 'none'],
		['Assigned to', 'w:me'],
		['Status', 'Todo']
	];
	let worstGroup = 0;
	let worstGroupFrame = 0;
	let worstGroupLong = 0;
	for (const [name, first] of groups) {
		await page.waitForTimeout(400);
		watched = await during(page, async () => {
			// the first column of the new ones, drawn (the Group by chip's list opened before)
			await page.getByRole('button', { name: /^Group by:/ }).click();
			await expect(page.getByRole('menu', { name: 'Group by' })).toBeVisible();
			ms = await clickUntil(page, '[aria-label="Group by"]', name, `[data-column="${first}"]:first-child`);
		});
		measures[`group${name.replace(/ /g, '')}Ms`] = ms;
		worstGroup = Math.max(worstGroup, ms);
		worstGroupFrame = Math.max(worstGroupFrame, watched.frame);
		worstGroupLong = Math.max(worstGroupLong, watched.longTask);
	}
	Object.assign(measures, { groupWorstMs: worstGroup, groupFrameMs: worstGroupFrame, groupLongTaskMs: worstGroupLong });

	// 3. a card dropped in another column: from the drop to the card there
	await page.getByRole('button', { name: /^Group by:/ }).click();
	await page.getByRole('menu', { name: 'Group by' }).getByRole('menuitemradio', { name: 'Priority' }).click();
	await expect(page.locator('[data-column="p4"] [data-task]').first()).toBeVisible();
	await page.waitForTimeout(400);
	const id = await page.locator('[data-column="p4"] [data-task]').first().getAttribute('data-task');
	watched = await during(page, async () => {
		const arrived = page.evaluate(
			(id) =>
				new Promise<number>((resolve) => {
					let t0 = 0;
					addEventListener('drop', () => (t0 = performance.now()), { capture: true, once: true });
					const check = () => {
						if (t0 > 0 && document.querySelector(`[data-column="p1"] [data-task="${id}"]`)) resolve(Math.round(performance.now() - t0));
						else requestAnimationFrame(check);
					};
					requestAnimationFrame(check);
				}),
			id
		);
		await page.locator(`[data-task="${id}"]`).dragTo(page.locator('[data-column="p1"]'));
		ms = await arrived;
	});
	Object.assign(measures, { dropMs: ms, dropFrameMs: watched.frame, dropLongTaskMs: watched.longTask });

	// 4. a key on the board: the next card is chosen, its task opens beside
	await page.keyboard.press('Escape');
	await page.waitForTimeout(400);
	watched = await during(page, async () => {
		await page.keyboard.press('j');
		await page.waitForTimeout(400);
	});
	Object.assign(measures, { keyFrameMs: watched.frame, keyLongTaskMs: watched.longTask });

	// 5. fifty more cards in a long column
	const more = page.locator('[data-column="p4"] button.more');
	await expect(more).toBeVisible();
	watched = await during(page, async () => {
		ms = await page.evaluate(async () => {
			const col = document.querySelector('[data-column="p4"]')!;
			const before = col.querySelectorAll('[data-task]').length;
			const t0 = performance.now();
			col.querySelector<HTMLButtonElement>('button.more')!.click();
			while (col.querySelectorAll('[data-task]').length === before) await new Promise((r) => requestAnimationFrame(r));
			return Math.round(performance.now() - t0);
		});
	});
	Object.assign(measures, { moreMs: ms, moreFrameMs: watched.frame, moreLongTaskMs: watched.longTask });

	mkdirSync('test-results', { recursive: true });
	writeFileSync(`test-results/perf-board-${browserName}.json`, JSON.stringify(measures, null, 2));
	await info.attach('measures', { body: JSON.stringify(measures, null, 2), contentType: 'application/json' });
	console.log(`board, ${browserName}${browserName === 'chromium' && slowdown > 1 ? ` (CPU ${slowdown}× slower)` : ''}:`, measures);

	expect.soft(measures.toBoardMs, 'from the list to the board').toBeLessThan(100);
	expect.soft(measures.groupWorstMs, 'other columns').toBeLessThan(100);
	expect.soft(measures.dropMs, 'a card dropped').toBeLessThan(200);
	expect.soft(measures.moreMs, 'more cards').toBeLessThan(100);
	if (browserName === 'chromium') {
		expect.soft(measures.toBoardLongTaskMs, 'long task from the list to the board').toBeLessThanOrEqual(70);
		expect.soft(measures.groupLongTaskMs, 'long task on other columns').toBeLessThanOrEqual(70);
		expect.soft(measures.dropLongTaskMs, 'long task after a drop').toBeLessThanOrEqual(70);
		expect.soft(measures.keyLongTaskMs, 'long task after a key').toBeLessThanOrEqual(50);
		expect.soft(measures.moreLongTaskMs, 'long task for more cards').toBeLessThanOrEqual(50);
	}
});
