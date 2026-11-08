import { sveltekit } from '@sveltejs/kit/vite';
import { SvelteKitPWA } from '@vite-pwa/sveltekit';
import { defineConfig } from 'vitest/config';

export default defineConfig({
	plugins: [
		sveltekit(),
		SvelteKitPWA({
			// our own service worker (src/service-worker.ts): app cache now, push and notification clicks later
			strategies: 'injectManifest',
			srcDir: 'src',
			filename: 'service-worker.ts',
			registerType: 'prompt',
			injectRegister: false,
			manifest: {
				name: 'Pallino',
				short_name: 'Pallino',
				description: 'Tasks and notes, on your computer, offline.',
				lang: 'en',
				start_url: '/tasks',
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
	build: { target: 'es2022' },
	server: {
		// one origin with pallino-cloud in development: /v1 goes to the local Go server
		proxy: { '/v1': 'http://localhost:8080' }
	},
	test: {
		include: ['src/**/*.test.ts'],
		environment: 'node'
	}
});
