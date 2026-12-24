import { defineConfig, devices } from '@playwright/test';

/*
 * End-to-end tests and the performance thresholds of docs/WEB.md §2, on Linux, with Chromium (CPU slowed 4× in the
 * @perf tests) and Firefox. They run against the production build, served as pallino-cloud will serve it:
 *
 *   npm run build && npm run test:e2e
 */
export default defineConfig({
	testDir: 'tests',
	// the tests against Pallino Cloud have their own configuration (playwright.cloud.config.ts)
	testIgnore: 'cloud.spec.ts',
	timeout: 90_000,
	expect: { timeout: 10_000 },
	fullyParallel: false,
	workers: 1,
	retries: process.env.CI ? 1 : 0,
	reporter: process.env.CI ? [['list'], ['html', { open: 'never' }]] : 'list',
	use: {
		baseURL: 'http://localhost:4173',
		trace: 'off',
		viewport: { width: 1440, height: 960 }
	},
	projects: [
		{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 960 } } },
		{
			name: 'firefox',
			use: {
				...devices['Desktop Firefox'],
				viewport: { width: 1440, height: 960 },
				// The app asks to keep its data (AppContainer.ts) and Firefox asks the person, in a panel of its own over the top of
				// the page, that takes the pointer from what is under it: answered yes, as Chromium does by itself.
				launchOptions: {
					firefoxUserPrefs: { 'dom.storageManager.prompt.testing': true, 'dom.storageManager.prompt.testing.allow': true }
				}
			}
		}
	],
	webServer: {
		command: 'node scripts/serve.mjs 4173',
		url: 'http://localhost:4173',
		reuseExistingServer: !process.env.CI
	}
});
