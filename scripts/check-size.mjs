#!/usr/bin/env node
/*
 * The weight threshold of docs/WEB.md §2: the JavaScript a first visit to /tasks loads, compressed, without SQLite's
 * WebAssembly and the workers (they load in the worker, and stay cached): under 200 KB. It opens the built app in
 * Chromium, as a user would, and gzips what the page asked for. The worker, the WebAssembly and CodeMirror (loaded when
 * a note is edited) are reported apart.
 *
 *   npm run build && node scripts/check-size.mjs
 */
import { readFileSync, existsSync } from 'node:fs';
import { join } from 'node:path';
import { gzipSync } from 'node:zlib';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { chromium } from '@playwright/test';

const LIMIT = 200 * 1024;
const root = fileURLToPath(new URL('..', import.meta.url));
const build = join(root, 'build');
if (!existsSync(join(build, 'index.html'))) {
	console.error('No build: run npm run build first');
	process.exit(1);
}

const port = 4199;
const server = spawn(process.execPath, [join(root, 'scripts', 'serve.mjs'), String(port)], { stdio: 'ignore' });
await new Promise((r) => setTimeout(r, 600));

const gz = (path) => gzipSync(readFileSync(join(build, path)), { level: 9 }).length;
const kb = (n) => `${(n / 1024).toFixed(1)} KB`;

try {
	const browser = await chromium.launch();
	const page = await browser.newPage();
	const page_js = new Set();
	const worker_js = new Set();
	const wasm = new Set();
	page.on('request', (req) => {
		const url = new URL(req.url());
		if (url.origin !== `http://localhost:${port}`) return;
		if (url.pathname.endsWith('.wasm')) wasm.add(url.pathname);
		else if (url.pathname.endsWith('.js')) (url.pathname.includes('/workers/') || url.pathname.includes('worker') ? worker_js : page_js).add(url.pathname);
	});
	await page.goto(`http://localhost:${port}/tasks`);
	await page.waitForSelector('text=Welcome to Pallino', { timeout: 20_000 });
	await page.waitForTimeout(1500);
	await browser.close();

	const initial = [...page_js].filter((p) => p !== '/service-worker.js' && !p.includes('workbox'));
	const sum = (list) => list.reduce((n, p) => n + gz(p.slice(1)), 0);
	const total = sum(initial);
	console.log(`Initial JavaScript (${initial.length} files, gzip): ${kb(total)} (threshold ${kb(LIMIT)})`);
	console.log(`Database worker JavaScript (gzip): ${kb(sum([...worker_js]))}`);
	console.log(`SQLite WebAssembly (gzip): ${kb(sum([...wasm]))}`);
	if (total > LIMIT) {
		console.error('Over the threshold of docs/WEB.md §2');
		process.exitCode = 1;
	}
} finally {
	server.kill();
}
