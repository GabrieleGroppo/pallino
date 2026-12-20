import { realpathSync } from 'node:fs';
import { sveltekit } from '@sveltejs/kit/vite';
import { SvelteKitPWA } from '@vite-pwa/sveltekit';
import type { Plugin } from 'vite';
import { defineConfig } from 'vitest/config';

/**
 * KaTeX's stylesheet with only its woff2 fonts (every browser the app supports reads them): its woff and ttf copies
 * would be built for nothing. The woff2 ones are cached with the app, so formulas draw offline too.
 */
const katexWoff2Only: Plugin = {
	name: 'katex-woff2-only',
	enforce: 'pre',
	transform(code, id) {
		if (!/[\\/]katex[\\/]dist[\\/]katex(\.min)?\.css($|\?)/.test(id)) return null;
		return { code: code.replace(/,\s*url\([^)]+\.(?:woff|ttf)\)\s*format\(["'](?:woff|truetype)["']\)/g, ''), map: null };
	}
};

// The shared Kotlin/JS core keeps its name in the build: the size check (scripts/check-size.mjs) reports it apart from
// the first visit's JavaScript, as it does the database's worker, since it loads beside the database. Every other
// chunk name (workers and SSR included) is left alone.
const coreChunk: Plugin = {
	name: 'kotlin-core-chunk',
	apply: 'build',
	outputOptions(output) {
		const pattern = output.chunkFileNames;
		if (typeof pattern !== 'string' || !pattern.endsWith('/chunks/[hash].js')) return;
		output.chunkFileNames = (chunk) => (chunk.name === 'kotlinCore' ? pattern.replace('[hash]', '[name].[hash]') : pattern);
	}
};

export default defineConfig({
	plugins: [
		katexWoff2Only,
		coreChunk,
		sveltekit(),
		SvelteKitPWA({
			// our own service worker (src/service-worker.ts): app cache now, push and notification clicks later
			strategies: 'injectManifest',
			srcDir: 'src',
			filename: 'service-worker.ts',
			registerType: 'prompt',
			injectRegister: false,
			// from the root, whatever page registers it: SvelteKit's relative paths would make it
			// "./service-worker.js", which on /note/<id> is /note/service-worker.js (the app's HTML)
			base: '/',
			buildBase: '/',
			scope: '/',
			manifest: {
				name: 'Pallino',
				short_name: 'Pallino',
				description: 'Tasks and notes, on your computer, offline.',
				lang: 'en',
				// the app opens where it was last (routes/+page.ts)
				start_url: '/',
				scope: '/',
				display: 'standalone',
				background_color: '#2A2A33',
				theme_color: '#2A2A33',
				icons: [
					{ src: '/icons/icon-192.png', sizes: '192x192', type: 'image/png' },
					{ src: '/icons/icon-512.png', sizes: '512x512', type: 'image/png' },
					{ src: '/icons/icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' }
				],
				shortcuts: [
					{ name: 'Tasks', url: '/tasks' },
					{ name: 'Notes', url: '/notes' },
					{ name: 'Add', url: '/tasks?add=1' }
				]
			},
			injectManifest: {
				globPatterns: ['client/**/*.{js,css,html,ico,png,svg,woff2,wasm,webmanifest}'],
				// SQLite's WebAssembly is about 1 MB: it is cached too, so the app opens offline
				maximumFileSizeToCacheInBytes: 4 * 1024 * 1024
			},
			kit: { adapterFallback: 'index.html', spa: true },
			devOptions: { enabled: false }
		})
	],
	worker: { format: 'es' },
	optimizeDeps: { exclude: ['@sqlite.org/sqlite-wasm'] },
	build: {
		target: 'es2022',
		// a font is always a file of its own: the CSP takes fonts only from the app (font-src 'self'), not data: URLs
		assetsInlineLimit: (file) => (/\.woff2?$/.test(file) ? false : undefined)
	},
	server: {
		// one origin with pallino-cloud in development: /v1 goes to the local Go server
		proxy: { '/v1': 'http://localhost:8080' },
		// A worktree may link its dependencies to the main checkout. Vite resolves the real paths of WASM and fonts.
		fs: { allow: ['demo', realpathSync('node_modules')] }
	},
	test: {
		include: ['src/**/*.test.ts'],
		setupFiles: ['src/vitest.setup.ts'],
		environment: 'node'
	}
});
