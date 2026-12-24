import { mkdirSync, writeFileSync } from 'node:fs';
import { expect, test, type Page } from '@playwright/test';
import { TODAY, datasetPath, restoreBackup, start } from './helpers';

/*
 * Notes on the realistic archive (scripts/gen-dataset.mjs: 10,000 tasks, 3,000 notes from 0.5 to 30 KB, about 15 MB
 * of text): what the archive of the repository, 0.7 MB in all, can't show. The thresholds are the plan's (docs/WEB.md
 * §2): the list open in under a second, back to it from a note and a key in the search each under 100 ms. Chromium
 * runs with the CPU slowed 4×, Firefox at full speed. The measures go to test-results/notes-perf-<browser>.json.
 */

declare global {
	interface Window {
		__long: { start: number; duration: number }[];
		__events: { name: string; start: number; duration: number }[];
		__firstCard: number | null;
	}
}

async function observe(page: Page) {
	await page.addInitScript(() => {
		window.__long = [];
		window.__events = [];
		window.__firstCard = null;
		try {
			new PerformanceObserver((list) => {
				for (const e of list.getEntries()) window.__long.push({ start: e.startTime, duration: e.duration });
			}).observe({ type: 'longtask', buffered: true });
		} catch {
			// Firefox: no long tasks
		}
		try {
			new PerformanceObserver((list) => {
				for (const e of list.getEntries()) window.__events.push({ name: e.name, start: e.startTime, duration: e.duration });
			}).observe({ type: 'event', durationThreshold: 16, buffered: true } as PerformanceObserverInit);
		} catch {
			// no Event Timing: the keys are measured by their frames
		}
		new MutationObserver(() => {
			if (window.__firstCard == null && document.querySelector('[data-note]')) window.__firstCard = performance.now();
		}).observe(document, { childList: true, subtree: true });
	});
}

const now = (page: Page) => page.evaluate(() => performance.now());
const worstSince = (page: Page, since: number) =>
	page.evaluate((t) => Math.max(0, ...window.__long.filter((l) => l.start >= t).map((l) => l.duration)), since);

/** From a click on the [index]th card to the note's text, then back to the list's first card: both in ms. */
async function openAndBack(page: Page, index: number) {
	return page.evaluate(async (i) => {
		const frame = () => new Promise((r) => requestAnimationFrame(r));
		const t0 = performance.now();
		(document.querySelectorAll('[data-note]')[i] as HTMLElement).click();
		while (!document.querySelector('.note-page .cm-line')) await frame();
		await frame();
		const opened = performance.now() - t0;
		await new Promise((r) => setTimeout(r, 300));
		const t1 = performance.now();
		history.back();
		// the note may be over the list, that is there all along: it has to be gone too
		while (!document.querySelector('[data-note]') || document.querySelector('.note-page')) await frame();
		await frame();
		return { opened, back: performance.now() - t1 };
	}, index);
}

test('Notes on a realistic archive @perf', async ({ page, browserName }, info) => {
	test.setTimeout(420_000);
	await observe(page);
	await start(page, false);
	await restoreBackup(page, datasetPath('realistic'));
	await page.goto(`/notes?today=${TODAY}`);
	await page.waitForFunction(() => navigator.serviceWorker?.controller != null, null, { timeout: 30_000 });

	const slowdown = Number(process.env.PERF_CPU_SLOWDOWN ?? 4);
	if (browserName === 'chromium' && slowdown > 1) {
		const cdp = await page.context().newCDPSession(page);
		await cdp.send('Emulation.setCPUThrottlingRate', { rate: slowdown });
	}
	const measures: Record<string, number> = {};

	// 1. opening from the cache on Notes: the first card, and the longest block meanwhile
	await page.reload();
	await page.waitForFunction(() => window.__firstCard != null, null, { timeout: 60_000 });
	measures.openToNotesMs = await page.evaluate(() => window.__firstCard!);
	await page.waitForTimeout(1500);
	measures.openLongTaskMs = await worstSince(page, 0);

	// 2. a note opened from its card, and back to the list: three times, the slowest counts
	const backs: number[] = [];
	const opens: number[] = [];
	for (const i of [2, 3, 4]) {
		const r = await openAndBack(page, i);
		opens.push(r.opened);
		backs.push(r.back);
		await page.waitForTimeout(400);
	}
	measures.openNoteMs = Math.max(...opens);
	measures.backToListMs = Math.max(...backs);

	// 3. the list where it was left: scrolled down, a note, back
	const scroller = page.locator('.column .scroller').first();
	await scroller.evaluate((el) => (el.scrollTop = 3000));
	await page.waitForTimeout(500);
	const scrolled = await scroller.evaluate((el) => el.scrollTop);
	await page.evaluate(() => (document.querySelectorAll('[data-note]')[2] as HTMLElement).click());
	await expect(page.locator('.note-page')).toBeVisible();
	await page.goBack();
	await expect(page.locator('.note-page')).toHaveCount(0);
	await expect(page.locator('[data-note]').first()).toBeVisible();
	await page.waitForTimeout(500);
	measures.scrollMovedPx = Math.abs((await scroller.evaluate((el) => el.scrollTop)) - scrolled);

	// 4. the search: a word typed key by key; the slowest key, and the results after the last one
	await page.keyboard.press('Control+k');
	const field = page.getByRole('dialog', { name: 'Search' }).getByRole('searchbox');
	await expect(field).toBeVisible();
	await page.waitForTimeout(500);
	const typing = await now(page);
	await page.keyboard.type('budget review', { delay: 60 });
	const lastKey = await now(page);
	await expect(page.getByRole('dialog', { name: 'Search' }).getByRole('list', { name: 'Notes found' }).getByRole('listitem').first()).toBeVisible({ timeout: 10_000 });
	measures.searchResultsMs = (await now(page)) - lastKey;
	await page.waitForTimeout(300);
	measures.searchKeyMs = await page.evaluate(
		(t) => Math.max(0, ...window.__events.filter((e) => e.start >= t && ['keydown', 'keypress', 'beforeinput', 'input', 'keyup'].includes(e.name)).map((e) => e.duration)),
		typing
	);
	measures.searchLongTaskMs = await worstSince(page, typing);

	for (const k of Object.keys(measures)) measures[k] = Math.round(measures[k]);
	mkdirSync('test-results', { recursive: true });
	writeFileSync(`test-results/notes-perf-${browserName}.json`, JSON.stringify(measures, null, 2));
	await info.attach('measures', { body: JSON.stringify(measures, null, 2), contentType: 'application/json' });
	console.log(`${browserName}${browserName === 'chromium' && slowdown > 1 ? ` (CPU ${slowdown}× slower)` : ''}:`, measures);

	expect.soft(measures.openToNotesMs, 'open from the cache to the first card of Notes').toBeLessThan(1000);
	expect.soft(measures.backToListMs, 'back from a note to the list').toBeLessThan(100);
	expect.soft(measures.scrollMovedPx, 'the list where it was left').toBeLessThanOrEqual(40);
	expect.soft(measures.searchKeyMs, 'a key in the search').toBeLessThan(100);
});
