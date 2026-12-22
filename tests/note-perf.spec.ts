import { mkdirSync, writeFileSync } from 'node:fs';
import { expect, test, type Page } from '@playwright/test';
import { TODAY, datasetPath, restoreBackup, start } from './helpers';

/*
 * A heavy Markdown note (docs/WEB.md §2: "Anteprima Markdown di una nota da 150 KB: nel worker, senza bloccare la
 * pagina"): the note of 150 KB and the slow cases of the Android docs/MARKDOWN.md, opened, scrolled from top to bottom
 * and ticked, with the CPU 4× slower in Chromium. Nothing may block the page for more than 50 ms.
 */

const BIG_NOTE = '6f1c0000-0000-4000-8000-000000999999';

async function watch(page: Page) {
	await page.addInitScript(() => {
		const w = window as unknown as { __long: { start: number; duration: number }[] };
		w.__long = [];
		try {
			new PerformanceObserver((list) => {
				for (const e of list.getEntries()) w.__long.push({ start: e.startTime, duration: e.duration });
			}).observe({ type: 'longtask', buffered: true });
		} catch {
			// Firefox has no long tasks: its frames are measured
		}
	});
}

const now = (page: Page) => page.evaluate(() => performance.now());
const longest = (page: Page, since: number) =>
	page.evaluate((t) => Math.max(0, ...(window as unknown as { __long: { start: number; duration: number }[] }).__long.filter((l) => l.start >= t).map((l) => l.duration)), since);

/** The longest gap between two frames while [action] runs. */
async function frames(page: Page, action: () => Promise<void>): Promise<number> {
	await page.evaluate(() => {
		const w = window as unknown as { __gaps: number[]; __on: boolean };
		w.__gaps = [];
		w.__on = true;
		let last = performance.now();
		const tick = (t: number) => {
			w.__gaps.push(t - last);
			last = t;
			if (w.__on) requestAnimationFrame(tick);
		};
		requestAnimationFrame(tick);
	});
	await action();
	return page.evaluate(() => {
		const w = window as unknown as { __gaps: number[]; __on: boolean };
		w.__on = false;
		return Math.max(0, ...w.__gaps.slice(1));
	});
}

/** Note [id] opens locked, only read (the same editor as Live): what is measured here (a note opens written, Live, since the phone's 0.22). */
export async function locked(page: Page, id: string) {
	await page.evaluate((id) => {
		const all = JSON.parse(localStorage.getItem('pallino.noteModes') ?? '{}');
		all[id] = [1, 'l', Date.now()];
		localStorage.setItem('pallino.noteModes', JSON.stringify(all));
	}, id);
}

/** Opens a note from its card, as a click in the app (the list is loaded first): until its first blocks show. */
async function openNote(page: Page, title: string, during?: (gap: number) => void) {
	await page.goto(`/notes?today=${TODAY}&view=all`);
	const card = page.locator(`[data-note][aria-label="${title}"]`).first();
	await expect(card).toBeVisible();
	await locked(page, (await card.getAttribute('data-note'))!);
	await page.waitForTimeout(300);
	const t0 = await now(page);
	let firstMs = 0;
	let allMs = 0;
	const gap = await frames(page, async () => {
		await card.click();
		await expect(page.locator('.preview .cm-line').first()).toBeVisible({ timeout: 20_000 });
		firstMs = (await now(page)) - t0;
		// the editor reads the whole text as it opens: what shows is all there is to wait for
		allMs = firstMs;
		await page.waitForTimeout(500);
	});
	during?.(gap);
	return { t0, firstMs, allMs, gap };
}

test('a heavy Markdown note opens, scrolls and ticks without blocking @perf', async ({ page, browserName }, info) => {
	test.setTimeout(180_000);
	await watch(page);
	await start(page, false);
	await restoreBackup(page, datasetPath('heavy-notes'));
	// the plan's measure: Chromium with the CPU 4× slower; PERF_CPU_SLOWDOWN=1 measures at the machine's speed
	const slowdown = Number(process.env.PERF_CPU_SLOWDOWN ?? 4);
	if (browserName === 'chromium' && slowdown > 1) {
		const cdp = await page.context().newCDPSession(page);
		await cdp.send('Emulation.setCPUThrottlingRate', { rate: slowdown });
	}
	const m: Record<string, number> = {};

	// 1. open: the start at once, the rest from the worker
	const opened = await openNote(page, 'The big note');
	m.openFrameMs = opened.gap;
	m.openFirstBlocksMs = opened.firstMs;
	m.openAllReadMs = opened.allMs;
	m.openLongTaskMs = await longest(page, opened.t0);
	m.drawnBlocks = await page.locator('.preview .cm-line, .preview .cm-live-embed').count();

	// 2. scroll from top to bottom with the wheel, as fast as a flick (400 px a frame: four notches)
	const preview = page.locator('.preview');
	await preview.hover();
	const scrollStart = await now(page);
	m.scrollFrameMs = await frames(page, async () => {
		// at the end the wheel moves nothing more: the editor stops a few pixels before what it reckons the text's height
		for (let last = -1; ; ) {
			const top = await preview.evaluate((el) => el.scrollTop);
			if (top === last) break;
			last = top;
			await page.mouse.wheel(0, 400);
			await page.evaluate(() => new Promise((r) => requestAnimationFrame(() => r(null))));
		}
	});
	m.scrollLongTaskMs = await longest(page, scrollStart);
	await expect(page.locator('.preview').getByText('A to-do', { exact: false }).last()).toBeVisible();

	// 3. back to the top in one jump, then the middle
	const jumpStart = await now(page);
	await page.evaluate(() => {
		const el = document.querySelector('.preview') as HTMLElement;
		el.scrollTop = 0;
	});
	// the note's "# The big note" leads its text, its first section under it
	await expect(page.locator('.preview').getByText('Section 1', { exact: true })).toBeVisible();
	await page.evaluate(() => {
		const el = document.querySelector('.preview') as HTMLElement;
		el.scrollTop = el.scrollHeight / 2;
	});
	await page.waitForTimeout(300);
	m.jumpLongTaskMs = await longest(page, jumpStart);

	// 4. tick a to-do in the middle: the box answers at once
	// one in sight, not among the lines drawn over it: a click would scroll to it, and other lines would be drawn
	const boxes = page.locator('.preview .cm-live-box[aria-checked="false"]');
	const inSight = await boxes.evaluateAll((all) => {
		const { top, bottom } = document.querySelector('.preview')!.getBoundingClientRect();
		return all.findIndex((el) => el.getBoundingClientRect().top > top + 100 && el.getBoundingClientRect().bottom < bottom - 100);
	});
	const box = boxes.nth(inSight);
	await expect(box).toBeVisible();
	// once ticked, [box] is the next one unticked: the ticked ones are counted
	const ticked = page.locator('.preview .cm-live-box[aria-checked="true"]');
	const before = await ticked.count();
	const tickStart = await now(page);
	m.tickFrameMs = await frames(page, async () => {
		await box.click();
		await expect(ticked).toHaveCount(before + 1);
		await page.waitForTimeout(500);
	});
	m.tickLongTaskMs = await longest(page, tickStart);

	// 5. the slow cases of docs/MARKDOWN.md
	for (const [key, title] of [
		['brackets', 'Slow: 50 KB of brackets'],
		['comments', 'Slow: 5,000 comments on a line'],
		['nested', 'Slow: 154 KB of nested styles'],
		['bold', 'Slow: 48 KB of bold']
	]) {
		const o = await openNote(page, title);
		await page.waitForTimeout(300);
		m[`${key}OpenMs`] = o.allMs;
		m[`${key}LongTaskMs`] = await longest(page, o.t0);
	}

	mkdirSync('test-results', { recursive: true });
	writeFileSync(`test-results/note-perf-${browserName}.json`, JSON.stringify(m, null, 2));
	await info.attach('measures', { body: JSON.stringify(m, null, 2), contentType: 'application/json' });
	console.log(`${browserName}${browserName === 'chromium' && slowdown > 1 ? ` (CPU ${slowdown}× slower)` : ''}:`, m);

	expect.soft(m.drawnBlocks, 'only the blocks in view are drawn').toBeLessThan(120);
	expect.soft(m.openFirstBlocksMs, 'the start of the note shows').toBeLessThan(500);
	expect.soft(m.scrollFrameMs, 'frames while scrolling').toBeLessThanOrEqual(50);
	if (browserName === 'chromium') {
		for (const key of ['openLongTaskMs', 'scrollLongTaskMs', 'jumpLongTaskMs', 'tickLongTaskMs', 'bracketsLongTaskMs', 'commentsLongTaskMs', 'nestedLongTaskMs', 'boldLongTaskMs']) {
			expect.soft(m[key], key).toBeLessThanOrEqual(50);
		}
	}
});
