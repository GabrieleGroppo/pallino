import { expect, test } from '@playwright/test';
import { start } from './helpers';

test('Profile saves both names together and keeps them after a reload', async ({ page }) => {
	await start(page, false);
	const you = page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Gabriele Groppo' });
	await you.click();
	await page.getByRole('link', { name: /^Profile and settings/ }).click();
	const first = page.getByLabel('First name');
	const last = page.getByLabel('Last name');
	const save = page.getByRole('button', { name: 'Save name' });
	await expect(save).toBeDisabled();
	await first.fill('  Ada  ');
	await last.fill(' Lovelace ');
	await expect(you).toBeVisible();

	// Writing another preference leaves the draft alone.
	const dark = page.getByRole('radio', { name: 'Dark', exact: true });
	await dark.click();
	await expect(dark).toBeChecked();
	await save.click();
	await expect(page.getByText('Name saved', { exact: true })).toBeVisible();
	await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link', { name: 'Ada Lovelace' })).toBeVisible();
	await expect(save).toBeDisabled();
	await page.reload();
	await expect(first).toHaveValue('Ada');
	await expect(last).toHaveValue('Lovelace');
});

test('on a phone Enter saves a local profile with just a first name', async ({ page }) => {
	await page.setViewportSize({ width: 390, height: 844 });
	await start(page, false);
	await page.getByRole('link', { name: /^You: / }).click();
	await page.getByRole('link', { name: /^Profile and settings/ }).click();
	const first = page.getByLabel('First name');
	await first.fill('   ');
	await expect(page.getByRole('button', { name: 'Save name' })).toBeDisabled();
	await expect(page.getByRole('alert')).toHaveText('Enter a first name.');
	await first.fill('Ada');
	const last = page.getByLabel('Last name');
	await last.fill('');
	await last.press('Enter');
	await expect(page.getByText('Name saved', { exact: true })).toBeVisible();
	await page.goto('/you');
	await expect(page.getByRole('heading', { level: 1 })).toHaveText('Ada');
	await page.goto('/profile');
	await expect(first).toHaveValue('Ada');
	await expect(last).toHaveValue('');
});

test('saving a signed-in profile requests a sync with both names', async ({ page }) => {
	let user = { id: '1', username: 'ada', email: 'ada@example.com', first_name: 'Ada', last_name: 'Lovelace' };
	const expires = new Date(Date.now() + 3_600_000).toISOString();
	await page.route('**/v1/capabilities', (route) => route.fulfill({ json: {} }));
	await page.route('**/v1/events', (route) => route.fulfill({ status: 503 }));
	await page.route('**/v1/auth/login', (route) =>
		route.fulfill({ json: { user, access_token: 'test', refresh_token: 'test', expires_at: expires, refresh_expires_at: expires } })
	);
	await page.route('**/v1/spaces', (route) => route.fulfill({ json: [] }));
	await page.route('**/v1/sync', (route) =>
		route.fulfill({ json: { revision: 1, next_since: 1, spaces: { spaces: route.request().postDataJSON().spaces ?? [] } } })
	);
	await page.route('**/v1/users/me', (route) => {
		if (route.request().method() === 'PATCH') user = { ...user, ...route.request().postDataJSON() };
		return route.fulfill({ json: user });
	});

	await start(page, false);
	await page.goto('/profile');
	const cloud = page.getByRole('region', { name: 'Pallino Cloud' });
	await cloud.getByLabel('Username or email').fill(user.email);
	await cloud.getByLabel('Password').fill('test');
	await cloud.getByRole('button', { name: 'Sign in' }).click();
	await expect(cloud.getByText('Ada Lovelace')).toBeVisible();
	const first = page.getByLabel('First name');
	const last = page.getByLabel('Last name');
	const save = page.getByRole('button', { name: 'Save name' });
	await expect(first).toHaveValue('Ada');
	await last.fill(' ');
	await expect(save).toBeDisabled();
	await first.fill('Grace');
	await last.fill('Hopper');
	await save.click();
	await expect(cloud.getByText('Grace Hopper')).toBeVisible();
});
