import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

// Optional PALLINO_BASELINE points to the unmodified production build on a separate local port.
// Each sample includes the input handler, Svelte update, highlighting and a forced layout.
// It does not measure paint, keyboard latency or initial module download.
async function sample(page: Page) {
	const field = page.getByRole('textbox', { name: 'Task', exact: true });
	const average = await field.evaluate(async (el: HTMLTextAreaElement) => {
		const lines = [
			'Chiamare Luca domani alle 17 entro venerdì !!! #lavoro',
			'Call the notary tomorrow at 5pm !!! #docs'
		];
		let n = 0;
		const begin = performance.now();
		for (const text of lines) {
			for (let i = 1; i <= text.length; i++) {
				el.value = text.slice(0, i);
				el.dispatchEvent(new InputEvent('input', { bubbles: true, data: text[i - 1] }));
				await Promise.resolve();
				await Promise.resolve();
				el.getBoundingClientRect();
				n++;
			}
		}
		return (performance.now() - begin) / n;
	});
	await expect(page.locator('.mk[data-mark="Tag"]')).toHaveText('#docs');
	return average;
}

test('@perf Add input and layout per character', async ({ browser, browserName, baseURL }) => {
	test.skip(browserName !== 'chromium', 'Compare production builds in Chromium');
	const baseline = process.env.PALLINO_BASELINE;
	const builds = baseline ? ['Original', 'TypeScript', 'Kotlin/JS'] : ['TypeScript', 'Kotlin/JS'];
	const runs: { name: string; page: Page; times: number[] }[] = [];
	try {
		for (const name of builds) {
			const page = await browser.newPage({ baseURL: name === 'Original' ? baseline : baseURL, serviceWorkers: 'block' });
			runs.push({ name, page, times: [] });
			await start(page, false);
			await page.keyboard.press('a');
			const add = page.getByRole('dialog', { name: 'Add', exact: true });
			await expect(add).toBeVisible();
			if (name === 'Kotlin/JS') {
				await add.getByRole('button', { name: /Core · TypeScript/ }).click();
				await page.getByRole('button', { name: 'Kotlin/JS' }).click();
				await expect(add.getByRole('button', { name: /Core · Kotlin/ })).toBeVisible();
			}
		}
		for (let round = -3; round < 15; round++) {
			for (const run of runs) {
				const ms = await sample(run.page);
				if (round >= 0) run.times.push(ms);
			}
			runs.push(runs.shift()!);
		}
		for (const { name, times, page } of runs) {
			if (name !== 'Original') await expect(page.getByRole('button', { name: 'Core · ' + name })).toBeVisible();
			const median = times.sort((a, b) => a - b)[Math.floor(times.length / 2)];
			console.log(name, 'median, min, max of 15 runs (ms/input)', median.toFixed(3), times[0].toFixed(3), times[14].toFixed(3));
		}
	} finally {
		await Promise.all(runs.map(run => run.page.close()));
	}
});
