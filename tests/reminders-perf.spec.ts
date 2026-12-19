import { resolve } from 'node:path';
import { expect, test } from '@playwright/test';
import { build } from 'vite';

test.use({ timezoneId: 'Europe/Rome' });

test('@perf reminder checks for 10,000 tasks with and without a cached plan', async ({ page, browserName }) => {
	// Bundle the two real adapters together for this test only. Keep the optional engine off the initial page.
	const result = await build({
		configFile: false, logLevel: 'error',
		resolve: { alias: { $lib: resolve('src/lib') } },
		build: {
			write: false, target: 'es2022',
			lib: { entry: 'tests/reminderScan.ts', formats: ['iife'], name: 'reminderBench' }
		}
	});
	const bundle = Array.isArray(result) ? result[0] : result;
	if (!('output' in bundle)) throw Error('Missing reminder benchmark bundle');
	await page.addScriptTag({ content: bundle.output[0].code });
	const report = await page.evaluate(() =>
		(window as typeof window & { reminderBench: typeof import('./reminderScan') }).reminderBench.measure());
	expect(report.alarms).toBe(8333);
	expect(report.due).toBe(238);
	console.log(browserName, report.timings);
});
