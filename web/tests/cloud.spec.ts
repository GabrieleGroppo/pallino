import { createHash } from 'node:crypto';
import { expect, test, type Browser, type Locator, type Page } from '@playwright/test';
import { PALETTE_NAMES } from '../src/lib/ui/theme/palettes';
import { addTasks, noteText, openAdd, openSpace, unlockNote } from './helpers';

/*
 * The web app signed in to Pallino Cloud, in a real browser, as the server serves it (playwright.cloud.config.ts):
 * two computers of one account, then two accounts sharing a space. Each run makes its own accounts.
 */

const TODAY = '2026-11-04';
const PASSWORD = 'a long and unique test passphrase';
let n = 0;
const unique = (who: string) => `${who}${Date.now().toString(36)}${(n++).toString(36)}`;

async function computer(browser: Browser): Promise<Page> {
	const context = await browser.newContext();
	const page = await context.newPage();
	page.on('pageerror', (e) => console.log(`[page error] ${e.message}\n${e.stack}`));
	page.on('console', (m) => m.type() === 'error' && console.log(`[console] ${m.text()}`));
	return page;
}

async function startEmpty(page: Page, first: string) {
	await page.goto(`/tasks?today=${TODAY}`);
	await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeVisible();
	await page.getByLabel('First name').fill(first);
	await page.getByLabel('Last name').fill('Test');
	await page.getByRole('button', { name: 'Start empty' }).click();
	await expect(page.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeHidden();
}

function cloud(page: Page) {
	return page.getByRole('region', { name: 'Pallino Cloud' });
}

async function register(page: Page, who: string, first: string) {
	await page.goto('/profile');
	const c = cloud(page);
	await c.getByRole('tab', { name: 'Create an account' }).click();
	await c.getByLabel('First name').fill(first);
	await c.getByLabel('Last name').fill('Test');
	await c.getByLabel('Email').fill(`${who}@example.com`);
	await c.getByLabel('Username (optional)').fill(who);
	await c.getByLabel('Password').fill(PASSWORD);
	await c.getByRole('button', { name: 'Create the account' }).click();
	await expect(c.getByText(/In step with your account/)).toBeVisible();
}

async function addTask(page: Page, text: string) {
	await page.goto(`/tasks?today=${TODAY}`);
	await addTasks(page, text);
}

test('a task written on one computer shows on another of the same account, and back', async ({ browser }) => {
	const who = unique('ada');
	const a = await computer(browser);
	await startEmpty(a, 'Ada');
	await addTask(a, 'Written before signing in #docs');
	await register(a, who, 'Ada');
	await expect(cloud(a).getByText(/In step with your account/)).toBeVisible();

	// another computer: from the welcome, straight to the account
	const b = await computer(browser);
	await b.goto(`/tasks?today=${TODAY}`);
	await b.getByRole('button', { name: /I have a Pallino Cloud account/ }).click();
	await b.getByLabel('Username or email').fill(who);
	await b.getByLabel('Password').fill(PASSWORD);
	await b.getByRole('button', { name: 'Sign in to Pallino Cloud' }).click();
	await expect(b.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeHidden();
	await expect(b.locator('[data-task]').filter({ hasText: 'Written before signing in' })).toBeVisible();
	await expect(b.locator('[data-task]').filter({ hasText: 'Written before signing in' })).toContainText('#docs');

	// B completes it; A sees it go, live (SSE), without reloading
	await addTask(a, 'Stays open');
	await expect(b.locator('[data-task]').filter({ hasText: 'Stays open' })).toBeVisible();
	await b.getByRole('button', { name: 'Complete “Written before signing in”' }).click();
	await expect(a.locator('[data-task]').filter({ hasText: 'Written before signing in' })).toBeHidden();
	await expect(a.locator('[data-task]').filter({ hasText: 'Stays open' })).toBeVisible();

	// a note, with its text
	await a.goto(`/notes?today=${TODAY}`);
	const add = await openAdd(a);
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('# Shopping\n- bread\n- milk');
	await add.getByRole('button', { name: 'Save note' }).click();
	await expect(a.getByRole('article', { name: 'Shopping' })).toBeVisible();
	// the text rests 15 s after the last change before it goes
	await b.goto(`/notes?today=${TODAY}`);
	const card = b.getByRole('link', { name: /Shopping/ });
	await expect(card).toBeVisible({ timeout: 45_000 });
	await expect(card).toContainText('bread');
});

test('a space shared by link: the other account joins, and sees what is in it', async ({ browser }) => {
	const owner = unique('own');
	const member = unique('mem');
	const o = await computer(browser);
	await startEmpty(o, 'Olga');
	await register(o, owner, 'Olga');
	await addTask(o, 'Buy bread for everyone');
	await o.goto('/profile');
	await expect(cloud(o).getByText(/In step with your account/)).toBeVisible();
	await (await openSpace(o, 'Personal')).getByRole('button', { name: 'Invite…' }).click();
	// the code a phone reads, over its link
	await expect(o.getByRole('img', { name: 'QR code of the invitation' })).toBeVisible();
	const link = await o.getByLabel('Link of the invitation').inputValue();
	expect(link).toMatch(/\/invite#[A-Za-z0-9_-]{43}$/);

	// the link of the invitation opens the web app on Join; without an account, it waits for one
	const m = await computer(browser);
	await startEmpty(m, 'Marta');
	await m.goto(link.replace(/^https?:\/\/[^/]+/, ''));
	await expect(m.getByRole('heading', { name: 'Sign in first' })).toBeVisible();
	await m.getByRole('link', { name: 'Go to Profile' }).click();
	const c = cloud(m);
	await c.getByRole('tab', { name: 'Create an account' }).click();
	await c.getByLabel('First name').fill('Marta');
	await c.getByLabel('Last name').fill('Test');
	await c.getByLabel('Email').fill(`${member}@example.com`);
	await c.getByLabel('Password').fill(PASSWORD);
	await c.getByRole('button', { name: 'Create the account' }).click();
	await expect(m).toHaveURL(/\/invite$/);
	await expect(m.getByRole('heading', { name: 'Personal' })).toBeVisible();
	await m.getByRole('button', { name: /Join “Personal”/ }).click();
	await expect(m.locator('[data-task]').filter({ hasText: 'Buy bread for everyone' })).toBeVisible();
	const joined = m.getByRole('article', { name: /^Personal/ }).filter({ has: m.getByText(/Owned by @/) });
	// Another space on this account may have the same name.
	await m.goto('/spaces');
	await m.getByRole('link', { name: /^Personal/ }).filter({ hasText: /from @/ }).click();
	await expect(joined.getByText(/Owned by @/)).toBeVisible();
	await expect(joined.getByRole('button', { name: 'Leave' })).toBeVisible();
	// the owner was named in the space with the profile's name at the first invitation, not by the username
	await expect(joined.getByRole('button', { name: 'Edit Olga Test' })).toBeVisible();
	// its colour and shape are for each to choose: the member's is seen by them alone, chosen without the network too
	const look = (space: Locator, name: string) => space.getByRole('radio', { name });
	await expect(joined.getByText('Only you see your choice.')).toBeVisible();
	await m.context().setOffline(true);
	await look(joined, 'Red').click();
	await expect(look(joined, 'Red')).toBeChecked();
	await m.context().setOffline(false);
	const session = () => m.evaluate(() => JSON.parse(localStorage.getItem('pallino.cloud.session')!).access as string);
	const seen = async () => {
		const answer = await m.request.get('/v1/spaces', { headers: { Authorization: `Bearer ${await session()}` } });
		const all = (await answer.json()) as { role: string; palette: number }[] | { spaces: { role: string; palette: number }[] };
		return (Array.isArray(all) ? all : all.spaces).find((s) => s.role === 'member')?.palette;
	};
	await expect.poll(seen).toBe(PALETTE_NAMES.indexOf('Red'));
	await m.reload();
	await expect(look(joined, 'Red')).toBeChecked();
	const theirs = await openSpace(o, 'Personal');
	await expect(theirs.getByText('Only you see your choice.')).toHaveCount(0);
	await expect(look(theirs, 'Red')).not.toBeChecked();
	// a member neither renames nor deletes the owner's space
	await expect(joined.getByLabel('Space name')).toBeDisabled();
	await expect(joined.getByRole('button', { name: /^Delete Personal/ })).toHaveCount(0);
});

test('a picture of a note comes from the account: drawn once its bytes are the ones its name says, its room until then', async ({ browser }) => {
	const who = unique('pic');
	const a = await computer(browser);
	await startEmpty(a, 'Pia');
	await register(a, who, 'Pia');
	await expect(cloud(a).getByText(/In step with your account/)).toBeVisible();
	// a picture the phone uploaded to the space: a PNG of one pixel, named by its SHA-256
	const png = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==', 'base64');
	const hash = createHash('sha256').update(png).digest('hex');
	const missing = 'a'.repeat(64);
	const status = await a.evaluate(
		async ({ bytes, hash }) => {
			const session = JSON.parse(localStorage.getItem('pallino.cloud.session')!);
			const auth = { Authorization: `Bearer ${session.access}` };
			const list = await (await fetch('/v1/spaces', { headers: auth })).json();
			const space = (Array.isArray(list) ? list : list.spaces)[0].id;
			const put = await fetch(`/v1/spaces/${space}/blobs/${hash}`, { method: 'PUT', headers: { ...auth, 'Content-Type': 'image/png' }, body: new Uint8Array(bytes) });
			return put.status;
		},
		{ bytes: [...png], hash }
	);
	expect(status).toBe(204);
	await a.goto(`/notes?today=${TODAY}`);
	const add = await openAdd(a);
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill(`# Pictures\n\nBefore\n\n![A pixel](img/${hash}.png)\n\n![Not there yet](img/${missing}.webp)`);
	await add.getByRole('button', { name: 'Save note' }).click();
	await expect(a.getByRole('article', { name: 'Pictures' })).toBeVisible();
	const picture = a.getByRole('img', { name: 'A pixel', exact: true });
	await expect(picture).toBeVisible();
	await expect.poll(() => picture.evaluate((img) => (img as HTMLImageElement).naturalWidth)).toBe(1);
	await expect(a.getByText('A pixel', { exact: true })).toBeVisible();
	await expect(a.getByRole('img', { name: 'Not there yet, on its way' })).toBeVisible();
	// kept in this browser: shown again without the account
	await a.reload();
	await expect(a.getByRole('img', { name: 'A pixel', exact: true })).toBeVisible();
	// its row says there is a picture
	await a.goto(`/notes?today=${TODAY}`);
	await expect(a.getByRole('link', { name: /Pictures/ })).toContainText('Picture');
});

test('a picture added on one computer is drawn on another of the account', async ({ browser }) => {
	const who = unique('add');
	const a = await computer(browser);
	await startEmpty(a, 'Ida');
	// added before signing in: it goes with its note, once its space is on the account
	await a.goto(`/notes?today=${TODAY}`);
	const add = await openAdd(a);
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('Holiday\nAt the sea');
	await add.getByRole('button', { name: 'Save note' }).click();
	await unlockNote(a);
	await a.locator('.cm-content').click();
	await a.keyboard.press('Control+End');
	const png = await a.evaluate(async () => {
		const canvas = new OffscreenCanvas(60, 30);
		const ctx = canvas.getContext('2d')!;
		ctx.fillStyle = '#08c';
		ctx.fillRect(0, 0, 60, 30);
		return [...new Uint8Array(await (await canvas.convertToBlob({ type: 'image/png' })).arrayBuffer())];
	});
	const pick = async (page: Page, bytes: number[]) => {
		const chooser = page.waitForEvent('filechooser');
		await page.getByRole('toolbar', { name: 'Formatting' }).getByRole('button', { name: 'Picture' }).click();
		await (await chooser).setFiles({ name: 'sea.png', mimeType: 'image/png', buffer: Buffer.from(bytes) });
	};
	await pick(a, png);
	await expect(a.locator('.cm-live-picture img')).toBeVisible();
	await register(a, who, 'Ida');

	const b = await computer(browser);
	await b.goto(`/tasks?today=${TODAY}`);
	await b.getByRole('button', { name: /I have a Pallino Cloud account/ }).click();
	await b.getByLabel('Username or email').fill(who);
	await b.getByLabel('Password').fill(PASSWORD);
	await b.getByRole('button', { name: 'Sign in to Pallino Cloud' }).click();
	await expect(b.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeHidden();
	await b.goto(`/notes?today=${TODAY}`);
	const card = b.locator('[data-note]').filter({ hasText: 'Holiday' });
	await expect(card).toBeVisible({ timeout: 45_000 });
	await expect(async () => {
		await b.goto(`/notes?today=${TODAY}`);
		await card.click();
		await expect(b.locator('.cm-live-picture img')).toBeVisible({ timeout: 8_000 });
	}).toPass({ timeout: 60_000 });
	await expect.poll(() => b.locator('.cm-live-picture img').evaluate((img) => (img as HTMLImageElement).naturalWidth)).toBe(60);

	// one added to a note already there, from the other side: the account has it before the note says so
	await unlockNote(b);
	await b.locator('.cm-content').click();
	await b.keyboard.press('Control+End');
	const sent = b.waitForResponse((r) => r.request().method() === 'PUT' && /\/v1\/spaces\/[^/]+\/blobs\/[0-9a-f]{64}$/.test(r.url()));
	const other = await b.evaluate(async () => {
		const canvas = new OffscreenCanvas(25, 50);
		canvas.getContext('2d')!.fillRect(0, 0, 25, 50);
		return [...new Uint8Array(await (await canvas.convertToBlob({ type: 'image/png' })).arrayBuffer())];
	});
	await pick(b, other);
	expect((await sent).status()).toBe(204);
	await expect(async () => {
		await a.goto(`/notes?today=${TODAY}`);
		await a.locator('[data-note]').filter({ hasText: 'Holiday' }).click();
		await expect(a.locator('.cm-live-picture img')).toHaveCount(2, { timeout: 6_000 });
	}).toPass({ timeout: 60_000 });
	await expect.poll(() => a.locator('.cm-live-picture img').nth(1).evaluate((img) => (img as HTMLImageElement).naturalHeight)).toBe(50);
});

test('a note written on two computers at once has what both wrote, also after a pause', async ({ browser }) => {
	const who = unique('two');
	const a = await computer(browser);
	await startEmpty(a, 'Ada');
	await a.goto(`/notes?today=${TODAY}`);
	const add = await openAdd(a);
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill('Trip\n\nHotel\n\nTickets');
	await add.getByRole('button', { name: 'Save note' }).click();
	await expect(a.locator('.cm-content')).toBeVisible();
	await register(a, who, 'Ada');

	const b = await computer(browser);
	await b.goto(`/tasks?today=${TODAY}`);
	await b.getByRole('button', { name: /I have a Pallino Cloud account/ }).click();
	await b.getByLabel('Username or email').fill(who);
	await b.getByLabel('Password').fill(PASSWORD);
	await b.getByRole('button', { name: 'Sign in to Pallino Cloud' }).click();
	await expect(b.getByRole('dialog', { name: 'Welcome to Pallino' })).toBeHidden();
	for (const page of [a, b]) {
		await page.goto(`/notes?today=${TODAY}`);
		await page.locator('[data-note]').filter({ hasText: 'Trip' }).click();
		await unlockNote(page);
	}
	await a.locator('.cm-line').filter({ hasText: 'Hotel' }).click();
	await a.keyboard.press('End');
	await a.keyboard.type(' in Rome');
	// its text rests some seconds before it goes: written meanwhile, and saved, this one is still here when that comes
	await b.waitForTimeout(6_000);
	await b.locator('.cm-line').filter({ hasText: 'Tickets' }).click();
	await b.keyboard.press('End');
	await b.keyboard.type(' bought');
	for (const page of [b, a]) await expect.poll(() => noteText(page), { timeout: 60_000 }).toContain('Hotel in Rome\n\nTickets bought');
	await b.keyboard.type('!');
	await expect.poll(() => noteText(a), { timeout: 60_000 }).toContain('Hotel in Rome\n\nTickets bought!');
	expect(await noteText(b)).toBe(await noteText(a));
});

test('an API key made in Connections does what it was allowed, is renamed, changed with the password, and revoked', async ({ browser }) => {
	const who = unique('key');
	const a = await computer(browser);
	await startEmpty(a, 'Kai');
	await register(a, who, 'Kai');
	await expect(cloud(a).getByText(/In step with your account/)).toBeVisible();
	await a.goto('/connections');
	const keys = a.getByRole('main');
	await expect(keys.getByText('No keys yet.')).toBeVisible();
	await keys.getByRole('button', { name: 'New key' }).click();
	await keys.getByLabel('Name', { exact: true }).fill('Claude Desktop');
	const tasks = keys.getByRole('group', { name: 'Tasks in Personal' });
	await tasks.getByLabel('Complete', { exact: true }).check();
	// completing brings reading with it
	await expect(tasks.getByLabel('Read', { exact: true })).toBeChecked();
	await keys.getByLabel('Your password').fill(PASSWORD);
	await keys.getByRole('button', { name: 'Create the key' }).click();
	const secret = (await keys.getByLabel('The new key').textContent())!.trim();
	expect(secret).toMatch(/^pallino_[A-Za-z0-9_-]{43}$/);
	await keys.getByRole('button', { name: 'Done' }).click();
	await expect(keys.getByRole('button', { name: 'Edit Claude Desktop' })).toContainText('Personal: tasks');
	await expect(keys.getByRole('button', { name: 'Edit Claude Desktop' })).toContainText('Never used');

	const agent = (path: string) =>
		a.evaluate(async ({ path, secret }) => (await fetch(path, { headers: { Authorization: `Bearer ${secret}` } })).status, { path, secret });
	expect(await agent('/v1/agent/spaces')).toBe(200);

	// renamed: no password
	await keys.getByRole('button', { name: 'Edit Claude Desktop' }).click();
	await keys.getByLabel('Name', { exact: true }).fill('Claude');
	await expect(keys.getByLabel('Your password')).toBeHidden();
	await keys.getByRole('button', { name: 'Save' }).click();
	await expect(a.getByText('“Claude” saved')).toBeVisible();

	// what it may do changes with the password, and a wrong one is said
	await keys.getByRole('button', { name: 'Edit Claude' }).click();
	await keys.getByRole('group', { name: 'Notes in Personal' }).getByLabel('Read', { exact: true }).check();
	await keys.getByLabel('Your password').fill('not the password at all');
	await keys.getByRole('button', { name: 'Save' }).click();
	await expect(keys.getByRole('alert')).toHaveText('Wrong password');
	await keys.getByLabel('Your password').fill(PASSWORD);
	await keys.getByRole('button', { name: 'Save' }).click();
	await expect(keys.getByRole('button', { name: 'Edit Claude' })).toContainText('Personal: tasks, notes');

	// revoked: refused from its next request
	await keys.getByRole('button', { name: 'Edit Claude' }).click();
	await keys.getByRole('button', { name: 'Revoke…' }).click();
	await a.getByRole('dialog', { name: 'Revoke “Claude”?' }).getByRole('button', { name: 'Revoke' }).click();
	await expect(keys.getByText('No keys yet.')).toBeVisible();
	expect(await agent('/v1/agent/spaces')).toBe(401);
});
