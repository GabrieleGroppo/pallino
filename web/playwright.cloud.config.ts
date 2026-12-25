import { defineConfig, devices } from '@playwright/test';

/*
 * The web app as pallino-cloud serves it, signed in to it: tests/cloud.spec.ts, against a server given by
 * TEST_CLOUD_URL that serves this build (WEB_DIR) with open registration. Two browsers are two contexts, each with
 * its own storage, as two computers would be:
 *
 *   npm run build
 *   WEB_DIR=$PWD/build go run ./cmd/api        (in pallino-cloud, with REGISTRATION_MODE=open)
 *   TEST_CLOUD_URL=http://127.0.0.1:8080 npm run test:cloud
 */
export default defineConfig({
	testDir: 'tests',
	testMatch: 'cloud.spec.ts',
	timeout: 120_000,
	expect: { timeout: 20_000 },
	fullyParallel: false,
	workers: 1,
	retries: process.env.CI ? 1 : 0,
	reporter: process.env.CI ? [['list'], ['html', { open: 'never', outputFolder: 'playwright-report-cloud' }]] : 'list',
	use: {
		baseURL: process.env.TEST_CLOUD_URL ?? 'http://127.0.0.1:8080',
		trace: 'off',
		viewport: { width: 1440, height: 960 }
	},
	projects: [{ name: 'chromium', use: { ...devices['Desktop Chrome'], viewport: { width: 1440, height: 960 } } }]
});
