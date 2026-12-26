import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

/* A forgotten password: asking for the link where one signs in, and the page the link opens (pallino-cloud's API.md). */

const SECRET = 'q0xw3T5yZr8AqL1mN7bVcD2eFgH4iJkP6sUoWtXv9-_';

/** What the server was sent at [path]; it answers [status], with [code] when it refuses. */
async function answers(page: Page, path: string, status: number, code = '') {
	const sent: unknown[] = [];
	await page.route(`**${path}`, (route) => {
		sent.push(route.request().postDataJSON());
		return code ? route.fulfill({ status, json: { error: { code, message: code } } }) : route.fulfill({ status, body: '' });
	});
	return sent;
}
const sendsEmails = (page: Page, yes: boolean) => page.route('**/v1/capabilities', (route) => route.fulfill({ json: { password_reset: yes } }));

test('the welcome asks for the link, where the server sends emails', async ({ page }) => {
	await sendsEmails(page, true);
	const asked = await answers(page, '/v1/auth/password/forgot', 202);
	await page.goto('/tasks');
	const welcome = page.getByRole('dialog', { name: 'Welcome to Pallino' });
	await welcome.getByRole('button', { name: /I have a Pallino Cloud account/ }).click();
	const forgot = welcome.getByRole('button', { name: 'Forgot password?' });
	await forgot.click();
	await expect(welcome.getByRole('alert')).toHaveText('Write your username or email first.');
	await welcome.getByLabel('Username or email').fill(' ada@example.com ');
	await forgot.click();
	await expect(welcome.getByRole('status')).toContainText('an email with a link to choose a new password is on its way');
	await expect(welcome.getByRole('alert')).toHaveCount(0);
	expect(asked).toEqual([{ email: 'ada@example.com' }]);
});

test('Profile asks for the link too, and says when the server refuses', async ({ page }) => {
	await sendsEmails(page, true);
	const asked = await answers(page, '/v1/auth/password/forgot', 202);
	await start(page, false);
	await page.goto('/profile');
	const cloud = page.getByRole('region', { name: 'Pallino Cloud' });
	const forgot = cloud.getByRole('button', { name: 'Forgot password?' });
	await forgot.click();
	await expect(cloud.getByRole('alert')).toHaveText('Write your username or email first.');
	await cloud.getByLabel('Username or email').fill('Ada');
	await forgot.click();
	await expect(cloud.getByRole('status')).toContainText('on its way');
	expect(asked).toEqual([{ username: 'ada' }]);

	await page.unroute('**/v1/auth/password/forgot');
	await answers(page, '/v1/auth/password/forgot', 429, 'rate_limited');
	await forgot.click();
	await expect(cloud.getByRole('alert')).toBeVisible();
	await expect(cloud.getByText('on its way')).toHaveCount(0);
});

test('a server without email offers no link', async ({ page }) => {
	await sendsEmails(page, false);
	const answered = page.waitForResponse('**/v1/capabilities');
	await page.goto('/tasks');
	await page.getByRole('button', { name: /I have a Pallino Cloud account/ }).click();
	await answered;
	await expect(page.getByLabel('Username or email')).toBeVisible();
	await expect(page.getByRole('button', { name: 'Forgot password?' })).toHaveCount(0);
});

test('the link chooses a new password in a browser that has never seen Pallino', async ({ page }) => {
	const chosen = await answers(page, '/v1/auth/password/reset', 204);
	await page.goto(`/reset#${SECRET}`);
	await expect(page.getByRole('heading', { name: 'Choose a new password' })).toBeVisible();
	await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toHaveCount(0);
	// the secret is out of the address bar
	await expect(page).toHaveURL('/reset');

	const password = page.getByLabel('New password');
	const change = page.getByRole('button', { name: 'Change the password' });
	await password.fill('too short');
	await change.click();
	expect(chosen).toEqual([]);
	await password.fill('a long and unique passphrase');
	await change.click();
	await expect(page.getByRole('heading', { name: 'Password changed' })).toBeVisible();
	expect(chosen).toEqual([{ token: SECRET, new_password: 'a long and unique passphrase' }]);

	// from here on it is Pallino's first run, as anywhere else
	await page.getByRole('link', { name: 'Sign in here' }).click();
	await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeVisible();
});

test('a link that no longer works says what to do, and a newer one works in the same tab', async ({ page }) => {
	await answers(page, '/v1/auth/password/reset', 410, 'gone');
	await page.goto(`/reset#${SECRET}`);
	await page.getByLabel('New password').fill('a long and unique passphrase');
	await page.getByRole('button', { name: 'Change the password' }).click();
	await expect(page.getByRole('heading', { name: 'This link no longer works' })).toBeVisible();
	await page.evaluate((secret) => (location.hash = secret), SECRET.replace('q', 'r'));
	await expect(page.getByLabel('New password')).toBeVisible();
	await expect(page).toHaveURL('/reset');
});
