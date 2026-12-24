import { writeFileSync, mkdirSync } from 'node:fs';
import { expect, test, type Page } from '@playwright/test';
import { TODAY, datasetPath, restoreBackup, start } from './helpers';

/*
 * The thresholds of docs/WEB.md §2, on the dataset of 10,000 tasks and 2,000 notes. Chromium runs with the CPU slowed
 * 4× (CDP Emulation.setCPUThrottlingRate); Firefox at full speed (it has no throttling and no long-task API, so its
 * frames are measured instead). The measures go to test-results/perf-<browser>.json.
 */

/** The note of 150 KB that scripts/gen-dataset.mjs makes. */
const BIG_NOTE = '6f1c0000-0000-4000-8000-000000999999';

declare global {
	interface Window {
		__long: { start: number; duration: number }[];
		__firstTask: number | null;
	}
}

async function observe(page: Page) {
	await page.addInitScript(() => {
		window.__long = [];
		window.__firstTask = null;
		try {
			new PerformanceObserver((list) => {
				for (const e of list.getEntries()) window.__long.push({ start: e.startTime, duration: e.duration });
			}).observe({ type: 'longtask', buffered: true });
		} catch {
			// Firefox: no long tasks; frames are measured
		}
		const seen = () => {
			if (window.__firstTask == null && document.querySelector('[data-task]')) window.__firstTask = performance.now();
		};
		new MutationObserver(seen).observe(document, { childList: true, subtree: true });
	});
}

/** The longest task (Chromium) and the longest frame since [since], both in ms. */
async function worstSince(page: Page, since: number) {
	return page.evaluate((t) => Math.max(0, ...window.__long.filter((l) => l.start >= t).map((l) => l.duration)), since);
}

/** Watches the frames while [action] runs: the longest gap between two of them. */
async function framesDuring(page: Page, action: () => Promise<void>) {
	await page.evaluate(() => {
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
	});
	await action();
	return page.evaluate(() => {
		const w = window as unknown as { __frames: number[]; __watch: boolean };
		w.__watch = false;
		// the first frame after the watch starts measures nothing
		return Math.max(0, ...w.__frames.slice(1));
	});
}

test('performance thresholds @perf', async ({ page, browserName }, info) => {
	test.setTimeout(300_000);
	await observe(page);
	await start(page, false);
	await restoreBackup(page, datasetPath());

	// the plan's measure: Chromium with the CPU 4× slower; PERF_CPU_SLOWDOWN=1 measures at the machine's speed
	const slowdown = Number(process.env.PERF_CPU_SLOWDOWN ?? 4);
	if (browserName === 'chromium' && slowdown > 1) {
		const cdp = await page.context().newCDPSession(page);
		await cdp.send('Emulation.setCPUThrottlingRate', { rate: slowdown });
	}
	const measures: Record<string, number> = {};

	// 1. opening from the cache to the Tasks list with its data (the service worker serves the app)
	await page.goto(`/tasks?today=${TODAY}`);
	await page.waitForFunction(() => navigator.serviceWorker?.controller != null, null, { timeout: 30_000 });
	await page.reload();
	await page.waitForFunction(() => window.__firstTask != null, null, { timeout: 30_000 });
	measures.openToTasksMs = await page.evaluate(() => window.__firstTask!);

	// 2. the list divided another way, then a filter: each changes it within 100 ms, without long tasks
	await page.waitForTimeout(500);
	const before = await page.evaluate(() => performance.now());
	const clicked = (what: string, name: string, said: string) =>
		page.evaluate(
			async ([what, name, said]) => {
				const text = () => document.querySelector(said)?.textContent ?? '';
				const was = text();
				const button = [...document.querySelectorAll<HTMLElement>(what)].find((b) => b.textContent?.trim() === name)!;
				const t0 = performance.now();
				button.click();
				while (text() === was) await new Promise((r) => requestAnimationFrame(r));
				return performance.now() - t0;
			},
			[what, name, said] as const
		);
	measures.groupClickMs = await clicked('[aria-label="Grouped by"] button', 'Priority', '[role="listbox"][aria-label="Tasks"] h2');
	await page.waitForTimeout(400);
	measures.groupLongTaskMs = await worstSince(page, before);
	await page.getByRole('button', { name: 'Filters: off' }).click();
	await expect(page.getByRole('dialog', { name: 'Filters' })).toBeVisible();
	await page.waitForTimeout(400);
	const filtering = await page.evaluate(() => performance.now());
	measures.filterClickMs = await clicked('dialog[open] [role="radio"]', 'Next 7 days', '[role="listbox"][aria-label="Tasks"] h2');
	await page.waitForTimeout(300);
	await page.keyboard.press('Escape');
	await page.waitForTimeout(300);
	measures.filterLongTaskMs = await worstSince(page, filtering);

	// 3. a key in the list: the next task opens
	const keyStart = await page.evaluate(() => performance.now());
	measures.keyFrameMs = await framesDuring(page, async () => {
		await page.keyboard.press('j');
		await page.waitForTimeout(400);
	});
	measures.keyLongTaskMs = await worstSince(page, keyStart);

	// 4. a note of 150 KB, locked: only read, the lines in sight
	await page.goto(`/notes?today=${TODAY}`);
	await expect(page.locator('[data-note]').first()).toBeVisible();
	// locked, only read
	await page.evaluate((id) => localStorage.setItem('pallino.noteModes', JSON.stringify({ [id]: [1, 'l', Date.now()] })), BIG_NOTE);
	const previewStart = await page.evaluate(() => performance.now());
	measures.previewFrameMs = await framesDuring(page, async () => {
		// from its card, as a click in the app; from a link of ours if the card isn't drawn (a long list)
		await page.evaluate((id) => {
			const card = document.querySelector(`a[href="/note/${id}"]`) as HTMLAnchorElement | null;
			if (card) return card.click();
			const a = document.createElement('a');
			a.href = `/note/${id}`;
			document.querySelector('main')!.append(a);
			a.click();
			a.remove();
		}, BIG_NOTE);
		await expect(page.getByRole('article', { name: 'The big note' })).toBeVisible({ timeout: 20_000 });
		await expect(page.locator('.note-page .cm-line').first()).toBeVisible({ timeout: 20_000 });
		await page.waitForTimeout(2500);
	});
	measures.previewLongTaskMs = await worstSince(page, previewStart);
	measures.previewBlocks = await page.locator('.note-page .cm-line, .note-page .cm-live-embed').count();

	// 5. typing in that note, unlocked: no frame over 50 ms
	await page.getByRole('button', { name: 'Locked', exact: true }).click();
	await expect(page.locator('.cm-content')).toBeVisible();
	await page.locator('.cm-content').click();
	await page.keyboard.press('Control+End');
	await page.waitForTimeout(800);
	const typeStart = await page.evaluate(() => performance.now());
	measures.typingFrameMs = await framesDuring(page, async () => {
		await page.keyboard.type(' typing at the end of a long note', { delay: 40 });
		await page.waitForTimeout(500);
	});
	measures.typingLongTaskMs = await worstSince(page, typeStart);
	// keys that go elsewhere take no time
	await expect(page.locator('.cm-content')).toContainText('typing at the end of a long note');

	mkdirSync('test-results', { recursive: true });
	writeFileSync(`test-results/perf-${browserName}.json`, JSON.stringify(measures, null, 2));
	await info.attach('measures', { body: JSON.stringify(measures, null, 2), contentType: 'application/json' });
	console.log(`${browserName}${browserName === 'chromium' && slowdown > 1 ? ` (CPU ${slowdown}× slower)` : ''}:`, measures);

	expect.soft(measures.openToTasksMs, 'open from the cache to the Tasks list').toBeLessThan(1000);
	expect.soft(measures.groupClickMs, 'the list divided another way').toBeLessThan(100);
	expect.soft(measures.filterClickMs, 'a filter click').toBeLessThan(100);
	if (browserName === 'chromium') {
		expect.soft(measures.groupLongTaskMs, 'long task as the list is divided another way').toBeLessThanOrEqual(50);
		expect.soft(measures.filterLongTaskMs, 'long task after a filter click').toBeLessThanOrEqual(50);
		expect.soft(measures.keyLongTaskMs, 'long task after a key').toBeLessThanOrEqual(50);
		expect.soft(measures.typingLongTaskMs, 'long task while typing in 150 KB').toBeLessThanOrEqual(50);
	}
	expect.soft(measures.typingFrameMs, 'frames while typing in 150 KB').toBeLessThanOrEqual(50);
});
