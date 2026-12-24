#!/usr/bin/env node
/*
 * Serves build/ as pallino-cloud will (docs/WEB.md §4): hashed assets cached for a year, index.html, the service
 * worker and the manifest never cached, and index.html for every other path (a single-page app). Files are read at
 * each request, so a new build is served without a restart. For the tests and for trying the build:
 *
 *   node scripts/serve.mjs [port]
 */
import { createServer } from 'node:http';
import { readFile, stat } from 'node:fs/promises';
import { extname, join, normalize } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(fileURLToPath(new URL('..', import.meta.url)), 'build');
const port = Number(process.argv[2] ?? process.env.PORT ?? 4173);
const TYPES = {
	'.html': 'text/html; charset=utf-8',
	'.js': 'text/javascript; charset=utf-8',
	'.css': 'text/css; charset=utf-8',
	'.json': 'application/json',
	'.webmanifest': 'application/manifest+json',
	'.wasm': 'application/wasm',
	'.png': 'image/png',
	'.svg': 'image/svg+xml',
	'.ico': 'image/x-icon',
	'.woff2': 'font/woff2'
};

async function file(path) {
	try {
		const s = await stat(path);
		return s.isFile() ? path : null;
	} catch {
		return null;
	}
}

createServer(async (req, res) => {
	const url = new URL(req.url ?? '/', 'http://localhost');
	const safe = normalize(decodeURIComponent(url.pathname)).replace(/^(\.\.[/\\])+/, '');
	const found = (await file(join(root, safe))) ?? (await file(join(root, safe, 'index.html')));
	const path = found ?? join(root, 'index.html');
	try {
		const body = await readFile(path);
		const immutable = url.pathname.startsWith('/_app/immutable/');
		res.writeHead(200, {
			'Content-Type': TYPES[extname(path)] ?? 'application/octet-stream',
			'Cache-Control': immutable ? 'public, max-age=31536000, immutable' : 'no-cache',
			'X-Content-Type-Options': 'nosniff'
		});
		res.end(body);
	} catch {
		res.writeHead(404).end('Not found: run npm run build first');
	}
}).listen(port, () => console.log(`Pallino on http://localhost:${port}`));
