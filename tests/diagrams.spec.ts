import { expect, test, type Locator, type Page } from '@playwright/test';
import { fireworks, lockNote, start, TODAY } from './helpers';

/* A note's diagrams (```mermaid), as the phone draws them: docs/DIAGRAMS.md of the Android app is the contract. */

const FLOW = 'flowchart TD\n  A[Start] --> B{Ready?}\n  B -->|yes| C[Go]\n  B -->|no| A';
const block = (source: string) => '```mermaid\n' + source + '\n```';

/** A note made from Add, its first heading its name, and its page, locked: its preview. */
async function note(page: Page, title: string, text: string): Promise<Locator> {
	await page.keyboard.press('n');
	const add = page.getByRole('dialog', { name: 'Add' });
	await add.getByRole('radio', { name: 'Note' }).click();
	await add.getByRole('textbox', { name: 'Note text' }).fill(`# ${title}\n\n${text}`);
	await add.getByRole('button', { name: 'Save' }).click();
	const pane = page.getByRole('article', { name: title });
	await expect(pane).toBeVisible();
	await lockNote(page);
	return pane;
}

/** The SVG an <img> shows. */
const svgOf = async (img: Locator) => decodeURIComponent((await img.getAttribute('src'))!.replace(/^data:image\/svg\+xml;charset=utf-8,/, ''));

test.describe('Diagrams', () => {
	test('a mermaid block is drawn in the note, as a picture; other code stays code', async ({ page }) => {
		await start(page);
		const pane = await note(page, 'Flow', `Before\n\n${block(FLOW)}\n\n\`\`\`js\nconst a = 1\n\`\`\``);
		const img = pane.getByRole('img', { name: 'Diagram: flowchart' });
		await expect(img).toBeVisible();
		await expect.poll(() => img.evaluate((i: HTMLImageElement) => i.complete && i.naturalWidth)).toBeGreaterThan(50);
		expect(await svgOf(img)).toContain('Ready?');
		// its code isn't shown, the other block's is
		await expect(pane.locator('pre.code')).toHaveCount(1);
		await expect(pane.locator('pre.code')).toHaveText('const a = 1');
		// never wider than the page
		const [i, p] = [(await img.boundingBox())!, (await pane.boundingBox())!];
		expect(i.x).toBeGreaterThanOrEqual(p.x);
		expect(i.x + i.width).toBeLessThanOrEqual(p.x + p.width);
	});

	test('a code block has Copy, which takes it whole', async ({ page }) => {
		await start(page);
		const pane = await note(page, 'Snippet', 'Before\n\n```js\nconst a = 1\nconst b = 2\n```');
		// what the clipboard is given, the same in every browser
		await page.evaluate(() => {
			const w = window as unknown as { copied: string[] };
			w.copied = [];
			navigator.clipboard.writeText = async (t: string) => void w.copied.push(t);
		});
		await pane.getByRole('button', { name: 'Copy code' }).click();
		await expect(pane.getByRole('button', { name: 'Copied' })).toBeVisible();
		expect(await page.evaluate(() => (window as unknown as { copied: string[] }).copied)).toEqual(['const a = 1\nconst b = 2']);
		await expect(pane.getByRole('button', { name: 'Copy code' })).toBeVisible();
	});

	test('every kind of diagram is drawn', async ({ page }) => {
		await start(page);
		const kinds: Record<string, string> = {
			flowchart: FLOW,
			sequenceDiagram: 'sequenceDiagram\n  Alice->>Bob: Hi\n  Note over Alice,Bob: a note\n  Bob-->>Alice: Hello',
			classDiagram: 'classDiagram\n  Animal <|-- Duck\n  Animal : +int age\n  Duck : +swim()',
			'stateDiagram-v2': 'stateDiagram-v2\n  [*] --> Still\n  Still --> Moving\n  Moving --> [*]',
			erDiagram: 'erDiagram\n  CUSTOMER ||--o{ ORDER : places\n  ORDER {\n    int id\n  }',
			gantt: 'gantt\n  dateFormat YYYY-MM-DD\n  section Work\n  One :a, 2026-11-01, 5d\n  Two :after a, 3d',
			pie: 'pie title Pets\n  "Dogs" : 40\n  "Cats" : 60',
			mindmap: 'mindmap\n  root((Pallino))\n    Tasks\n    Notes\n      Diagrams',
			gitGraph: 'gitGraph\n  commit\n  branch dev\n  commit\n  checkout main\n  merge dev',
			journey: 'journey\n  title My day\n  section Work\n    Write: 5: Me\n    Meet: 2: Me, You',
			timeline: 'timeline\n  title Story\n  2025 : Android\n  2026 : Web',
			quadrantChart: 'quadrantChart\n  x-axis Low --> High\n  y-axis Few --> Many\n  A: [0.3, 0.6]'
		};
		const pane = await note(page, 'Kinds', Object.values(kinds).map(block).join('\n\n'));
		// the note's editor draws the lines in sight: each diagram, in order, as the page scrolls down to it
		const scroller = pane.locator('.preview');
		for (const kind of Object.keys(kinds)) {
			const img = pane.getByRole('img', { name: `Diagram: ${kind}`, exact: true });
			await expect(async () => {
				if ((await img.count()) === 0) await scroller.evaluate((el) => el.scrollBy(0, el.clientHeight / 2));
				await expect(img).toBeVisible({ timeout: 2_000 });
			}).toPass({ timeout: 40_000 });
		}
		await expect(pane.locator('[data-diagram="failed"]')).toHaveCount(0);
		// each one a picture the browser can show
		for (const img of await pane.locator('.diagram img').all()) await expect.poll(() => img.evaluate((i: HTMLImageElement) => i.complete && i.naturalWidth)).toBeGreaterThan(20);
	});

	test('one with a mistake shows its code and what is wrong; too long, or not closed, its text', async ({ page }) => {
		await start(page);
		const long = `graph TD\n  A["${'long '.repeat(4100)}"]`;
		const pane = await note(page, 'Mistakes', `${block('flowchart TD\n  A --> --> B')}\n\n${block(long)}\n\n${block(FLOW)}\n\n\`\`\`mermaid\nnot closed`);
		const failed = pane.locator('[data-diagram="failed"]');
		await expect(failed).toHaveCount(1);
		await expect(failed.locator('pre.code')).toContainText('A --> --> B');
		await expect(failed.locator('.reason')).toContainText('Parse error on line 2');
		// a mistake doesn't stop the ones after it
		await expect(pane.getByRole('img', { name: 'Diagram: flowchart' })).toBeVisible();
		await expect(pane.locator('[data-diagram="code"] pre.code')).toHaveCount(1);
		await expect(pane.getByText('not closed')).toBeVisible();
	});

	test('a diagram asks nothing of the network and runs nothing', async ({ page }) => {
		const asked: string[] = [];
		await page.route('https://pallino-test.example/**', (route) => {
			asked.push(route.request().url());
			void route.abort();
		});
		await start(page);
		const pane = await note(
			page,
			'Not trusted',
			[
				block('flowchart TD\n  A@{ img: "https://pallino-test.example/a.png", label: "x", h: 40, w: 40 } --> B'),
				block('%%{init: {"themeCSS": "* { background: url(https://pallino-test.example/b.png) }  body { display: none }"}}%%\nflowchart TD\n  C --> D'),
				block('flowchart TD\n  E["<img src=x onerror=window.pwned=1><script>window.pwned=1</script>"] --> F\n  click E "javascript:window.pwned=1"'),
				block(FLOW)
			].join('\n\n')
		);
		await expect(pane.getByRole('img', { name: 'Diagram: flowchart' }).last()).toBeVisible();
		await expect(pane.locator('[data-diagram="code"]')).toHaveCount(0);
		// the picture from the web isn't had: that diagram is its code
		await expect(pane.locator('[data-diagram]').first()).toHaveAttribute('data-diagram', 'failed');
		expect(asked).toEqual([]);
		for (const frame of page.frames()) expect(await frame.evaluate(() => (window as Window & { pwned?: unknown }).pwned)).toBeUndefined();
		// its styles stay out of the app
		await expect(pane).toBeVisible();
	});

	test('is in the colours of the page, and again when they change', async ({ page }) => {
		await start(page);
		await fireworks(page);
		await page.goto(`/tasks?today=${TODAY}`);
		await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
		const pane = await note(page, 'Colours', block(FLOW));
		const img = pane.getByRole('img', { name: 'Diagram: flowchart' });
		await expect(img).toBeVisible();
		const light = await svgOf(img);
		// the page's ink, Pallino's, in Fireworks too
		expect(light).toContain('fill:#221a13');
		await page.evaluate(() => (document.documentElement.dataset.theme = 'dark'));
		await expect.poll(() => svgOf(img)).not.toBe(light);
		expect(await svgOf(img)).toContain('fill:#f4ede5');
	});

	test('a click opens it on the whole screen: the wheel and + make it larger, Esc closes it and not the note', async ({ page }) => {
		await start(page);
		await note(page, 'Viewer', block(FLOW));
		await page.goto(`/notes?today=${TODAY}`);
		await page.locator('[data-note]').filter({ hasText: 'Viewer' }).click();
		const pane = page.getByRole('article', { name: 'Viewer' });
		const open = pane.getByRole('button', { name: 'Diagram: flowchart' });
		const viewer = page.getByRole('dialog', { name: 'Diagram: flowchart' });
		await open.click();
		await expect(viewer).toBeVisible();
		const big = viewer.getByRole('img');
		const width = async () => (await big.boundingBox())!.width;
		const fit = await width();
		const box = (await big.boundingBox())!;
		expect(box.height).toBeLessThanOrEqual(960);
		await page.mouse.move(720, 480);
		await page.mouse.wheel(0, -400);
		await expect.poll(width).toBeGreaterThan(fit * 1.5);
		// a drag moves it, and isn't a click that closes it
		const before = (await big.boundingBox())!.x;
		await page.mouse.down();
		await page.mouse.move(820, 500, { steps: 4 });
		await page.mouse.up();
		await expect(viewer).toBeVisible();
		expect((await big.boundingBox())!.x - before).toBeGreaterThan(60);
		await page.keyboard.press('0');
		await expect.poll(width).toBeCloseTo(fit, 0);
		await page.keyboard.press('+');
		await expect.poll(width).toBeGreaterThan(fit * 1.1);
		await page.keyboard.press('Escape');
		await expect(viewer).toBeHidden();
		await expect(pane).toBeVisible();
		// and a click closes it
		await open.click();
		await expect(viewer).toBeVisible();
		await page.mouse.click(400, 300);
		await expect(viewer).toBeHidden();
		await expect(pane).toBeVisible();
	});

	test('is a thumbnail on its card; one longer than the start of the note, its first lines', async ({ page }) => {
		await start(page);
		await note(page, 'Short one', `Plan\n${block(FLOW)}`);
		await note(page, 'Long one', `Plan\n${block('flowchart TD\n' + '  A --> B\n'.repeat(120))}`);
		await page.goto(`/notes?today=${TODAY}`);
		const card = page.locator('[data-note]').filter({ hasText: 'Short one' });
		const thumb = card.getByRole('img', { name: 'Diagram: flowchart' });
		await expect(thumb).toBeVisible();
		const size = (await thumb.boundingBox())!;
		expect(size.height).toBeLessThanOrEqual(141);
		// not stretched
		const ratio = await thumb.evaluate((i: HTMLImageElement) => i.naturalWidth / i.naturalHeight);
		expect(size.width / size.height).toBeCloseTo(ratio, 1);
		const long = page.locator('[data-note]').filter({ hasText: 'Long one' });
		await expect(long.locator('code')).toHaveText(/^flowchart TD\n {2}A --> B\n {2}A --> B$/);
	});

	test('is in the PDF, black on white', async ({ page, context }) => {
		await context.addInitScript(() => {
			if (window.parent === window) return;
			window.print = () => {
				const top = window.parent as Window & { printed?: { diagrams: { alt: string; src: string; shown: boolean }[]; text: string } };
				top.printed = {
					diagrams: [...document.querySelectorAll<HTMLImageElement>('figure.diagram img')].map((i) => ({ alt: i.alt, src: decodeURIComponent(i.src), shown: i.naturalWidth > 0 })),
					text: document.body.textContent ?? ''
				};
				setTimeout(() => window.dispatchEvent(new Event('afterprint')), 0);
			};
		});
		await start(page);
		const pane = await note(page, 'On paper', `${block(FLOW)}\n\n${block('flowchart TD\n  A --> --> B')}`);
		await pane.getByRole('button', { name: 'More', exact: true }).click();
		await page.getByRole('menuitem', { name: /Export as PDF/ }).click();
		await expect.poll(() => page.evaluate(() => (window as Window & { printed?: unknown }).printed)).toBeTruthy();
		const printed = await page.evaluate(() => (window as unknown as { printed: { diagrams: { alt: string; src: string; shown: boolean }[]; text: string } }).printed);
		expect(printed.diagrams).toHaveLength(1);
		expect(printed.diagrams[0]).toMatchObject({ alt: 'Diagram: flowchart', shown: true });
		expect(printed.diagrams[0].src).toContain('fill:#111111');
		expect(printed.text).toContain('A --> --> B');
	});

	test('is drawn again after a reload, with the service worker and behind the headers pallino-cloud sends', async ({ page }) => {
		// internal/webapp/webapp.go: the app's pages can't be framed
		await page.route('**/*', async (route) => {
			if (route.request().resourceType() !== 'document') return route.fallback();
			const response = await route.fetch();
			await route.fulfill({
				response,
				headers: {
					...response.headers(),
					'content-security-policy': "frame-ancestors 'none'",
					'x-frame-options': 'DENY',
					'cross-origin-opener-policy': 'same-origin',
					'referrer-policy': 'same-origin'
				}
			});
		});
		await start(page);
		const pane = await note(page, 'Again', block(FLOW));
		await expect(pane.getByRole('img', { name: 'Diagram: flowchart' })).toBeVisible();
		await page.evaluate(() => navigator.serviceWorker.ready);
		await page.reload();
		await expect(pane).toBeVisible();
		await expect.poll(() => page.evaluate(() => navigator.serviceWorker.controller != null)).toBe(true);
		await expect(pane.getByRole('img', { name: 'Diagram: flowchart' })).toBeVisible();
	});

	test('is drawn offline, the first one too', async ({ page, context, browserName }) => {
		test.skip(browserName !== 'chromium', 'context.setOffline with a service worker is reliable in Chromium');
		await start(page);
		await page.evaluate(() => navigator.serviceWorker.ready);
		await page.reload();
		await expect(page.locator('.scroller[data-ready="true"]')).toBeVisible();
		await page.waitForFunction(() => navigator.serviceWorker.controller != null);
		await context.setOffline(true);
		const pane = await note(page, 'Offline', block(FLOW));
		await expect(pane.getByRole('img', { name: 'Diagram: flowchart' })).toBeVisible();
		await context.setOffline(false);
	});
});
