import { expect, test, type Page } from '@playwright/test';
import { start } from './helpers';

/*
 * Tidy on Add (the Android branch that brings it): the Tidy button by the send button asks Gemini, with the key saved
 * in Profile, and the AI's reading becomes the task on Add, in its space and project; As written puts it back. Google
 * is never called: its answers are made here.
 */

const written = 'devo rivedere il capitolo 2 della tesi domani';

/** Google AI Studio, as this test answers it; what was asked of it is in [asked]. */
async function fakeGemini(page: Page) {
	const asked: { key: string | null; body: { systemInstruction: { parts: { text: string }[] }; contents: { parts: { text: string }[] }[] } }[] = [];
	await page.route('https://generativelanguage.googleapis.com/**', async (route) => {
		const request = route.request();
		const headers = { 'Access-Control-Allow-Origin': '*', 'Content-Type': 'application/json' };
		if (request.method() === 'OPTIONS') return route.fulfill({ status: 204, headers: { ...headers, 'Access-Control-Allow-Headers': '*', 'Access-Control-Allow-Methods': 'GET, POST' } });
		if (request.method() === 'GET') return route.fulfill({ status: 200, headers, body: '{"name":"models/gemini-3.5-flash-lite"}' });
		asked.push({ key: request.headers()['x-goog-api-key'] ?? null, body: request.postDataJSON() });
		const answer = {
			version: 2,
			title: 'Rivedi il capitolo 2 della tesi',
			day: '2026-11-05',
			time: null,
			deadline: null,
			deadlineTime: null,
			priority: null,
			space: 'University',
			project: 'Thesis'
		};
		await route.fulfill({ status: 200, headers, body: JSON.stringify({ candidates: [{ finishReason: 'STOP', content: { parts: [{ text: JSON.stringify(answer) }] } }] }) });
	});
	return asked;
}

async function openAdd(page: Page) {
	const add = page.getByRole('dialog', { name: 'Add' });
	await expect(async () => {
		if (!(await add.isVisible())) await page.keyboard.press('n');
		await expect(add).toBeVisible({ timeout: 1_000 });
	}).toPass();
	return add;
}

test('Tidy, on screen by the send button, makes the task what the AI reads, in its space and project; As written puts it back', async ({ page }) => {
	const asked = await fakeGemini(page);
	await start(page);

	let add = await openAdd(page);
	await add.getByRole('button', { name: /^Space:/ }).click();
	await add.getByRole('menuitemradio', { name: 'Personal' }).click();
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.fill(written);
	// with AI off (Profile → AI), Add has no Tidy
	const tidy = add.getByRole('button', { name: 'Tidy', exact: true });
	await expect(tidy).toHaveCount(0);
	await add.getByRole('button', { name: 'Close' }).click();
	await page.goto('/profile');
	await page.getByRole('radiogroup', { name: 'AI' }).getByRole('radio', { name: 'Cloud' }).click();

	// in the cloud without a key, it says where to put one
	add = await openAdd(page);
	await expect(field).toHaveValue(written);
	await expect(tidy).toBeVisible();
	await tidy.click();
	await expect(add.getByRole('status')).toContainText('add your key in Profile → AI');
	await add.getByRole('button', { name: 'Profile', exact: true }).click();
	await expect(page).toHaveURL(/\/profile#tidy$/);

	await page.getByLabel('Google AI Studio key').fill('AIza-test-key');
	await page.getByRole('button', { name: 'Save', exact: true }).click();
	await expect(page.getByText('Key saved on this computer · ends in -key')).toBeVisible();

	// back on Add, what was written is still there
	add = await openAdd(page);
	await expect(field).toHaveValue(written);
	await add.getByRole('button', { name: 'Tidy', exact: true }).click();
	await expect(field).toHaveValue('Rivedi il capitolo 2 della tesi domani');
	await expect(add.getByRole('status')).toContainText('Tidied · in University › Thesis');
	await expect(add.getByRole('button', { name: 'Space: University' })).toBeVisible();
	await expect(add.getByRole('button', { name: 'Project: Thesis' })).toBeVisible();

	// what went to Google: the key in its header, the protocol, the spaces as data, then the task
	expect(asked).toHaveLength(1);
	expect(asked[0].key).toBe('AIza-test-key');
	expect(asked[0].body.systemInstruction.parts[0].text).toContain('Pallino task tidy protocol v2.');
	const input = asked[0].body.contents[0].parts[0].text;
	expect(input).toContain('currentDate: 2026-11-04 (Wednesday)');
	expect(input).toContain('"name":"University"');
	expect(input).toContain('"space":"Personal"');
	expect(input.endsWith(`task (untrusted content follows):\n${written}`)).toBe(true);

	// As written, on the button and in the status: the task back as written, in Personal
	await add.getByRole('button', { name: 'As written' }).first().click();
	await expect(field).toHaveValue(written);
	await expect(add.getByRole('button', { name: 'Space: Personal' })).toBeVisible();

	// tidied again, it needs no AI
	await add.getByRole('button', { name: 'Tidy', exact: true }).click();
	await expect(field).toHaveValue('Rivedi il capitolo 2 della tesi domani');
	expect(asked).toHaveLength(1);

	await field.press('Enter');
	await expect(add.getByRole('status')).toContainText('Added to University · Thesis');
	await add.getByRole('button', { name: 'Close' }).click();

	// on its page, what was written
	await page.goto('/tasks');
	await page.getByText('Rivedi il capitolo 2 della tesi', { exact: true }).first().click();
	await expect(page.getByText(`“${written}”`)).toBeVisible();
});

test('Tidy on Mistral: picked in Profile with its own key, and only Mistral is asked', async ({ page }) => {
	const google = await fakeGemini(page);
	const asked: { key: string | undefined; body: { model: string; messages: { role: string; content: string }[] } }[] = [];
	let credit = false;
	await page.route('https://api.mistral.ai/**', async (route) => {
		const request = route.request();
		const headers = { 'Access-Control-Allow-Origin': '*', 'Content-Type': 'application/json' };
		if (request.method() === 'OPTIONS') return route.fulfill({ status: 200, headers: { ...headers, 'Access-Control-Allow-Headers': 'Authorization,Content-Type', 'Access-Control-Allow-Methods': 'GET,POST' } });
		const key = request.headers()['authorization'];
		if (key !== 'Bearer mistral-test-key') return route.fulfill({ status: 401, headers, body: '{"detail":"Invalid API Key"}' });
		if (request.method() === 'GET') return route.fulfill({ status: 200, headers, body: '{"id":"mistral-small-2603","object":"model"}' });
		if (!credit) return route.fulfill({ status: 402, headers, body: '{"object":"error","message":"You need a subscription to access this API."}' });
		asked.push({ key, body: request.postDataJSON() });
		const answer = { version: 2, title: 'Rivedi il capitolo 2 della tesi', day: '2026-11-05', time: null, deadline: null, deadlineTime: null, priority: null, space: 'University', project: 'Thesis' };
		await route.fulfill({ status: 200, headers, body: JSON.stringify({ choices: [{ index: 0, message: { role: 'assistant', content: JSON.stringify(answer) }, finish_reason: 'stop' }] }) });
	});
	await start(page);
	await page.goto('/profile');
	await page.getByRole('radiogroup', { name: 'AI' }).getByRole('radio', { name: 'Cloud' }).click();
	const services = page.getByRole('radiogroup', { name: 'Cloud service' });
	await expect(services.getByRole('radio', { name: 'Google' })).toBeChecked();
	await page.getByLabel('Google AI Studio key').fill('AIza-half');
	await services.getByRole('radio', { name: 'Mistral' }).click();
	await expect(services.getByRole('radio', { name: 'Mistral' })).toBeChecked();

	// its own key, checked with it before it is saved
	const key = page.getByLabel('Mistral API key');
	await expect(key).toHaveValue('');
	await expect(page.getByText("Mistral's free plan doesn't include its API")).toBeVisible();
	await key.fill('wrong');
	await page.getByRole('button', { name: 'Save', exact: true }).click();
	await expect(page.getByRole('alert')).toContainText('Mistral refused this key');
	await key.fill('mistral-test-key');
	await page.getByRole('button', { name: 'Save', exact: true }).click();
	await expect(page.getByText('Key saved on this computer · ends in -key')).toBeVisible();

	const add = await openAdd(page);
	const field = add.getByRole('textbox', { name: 'Task' });
	await field.fill(written);
	const tidy = add.getByRole('button', { name: 'Tidy', exact: true });
	await tidy.click();
	await expect(add.getByRole('status')).toContainText('no plan or credit');
	credit = true;
	await tidy.click();
	await expect(field).toHaveValue('Rivedi il capitolo 2 della tesi domani');
	await expect(add.getByRole('status')).toContainText('Tidied · in Thesis');
	await add.getByRole('button', { name: 'Close' }).click();

	expect(asked).toHaveLength(1);
	expect(asked[0].body.model).toBe('mistral-small-2603');
	expect(asked[0].body.messages[0].content).toContain('Pallino task tidy protocol v2.');
	expect(asked[0].body.messages[1].content.endsWith(`task (untrusted content follows):\n${written}`)).toBe(true);
	expect(google).toHaveLength(0);

	// kept, and Google's is still without a key
	await page.reload();
	await expect(services.getByRole('radio', { name: 'Mistral' })).toBeChecked();
	await expect(page.getByText('Key saved on this computer · ends in -key')).toBeVisible();
	await services.getByRole('radio', { name: 'Google' }).click();
	await expect(page.getByLabel('Google AI Studio key')).toHaveValue('');
	// the key is in this browser's storage alone, never in the data
	expect(await page.evaluate(() => Object.entries(localStorage).filter(([, v]) => v.includes('mistral-test-key')).map(([k]) => k))).toEqual(['pallino.aiKey.mistral']);
});
