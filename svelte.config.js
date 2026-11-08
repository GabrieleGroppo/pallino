import adapter from '@sveltejs/adapter-static';
import { vitePreprocess } from '@sveltejs/vite-plugin-svelte';

/**
 * A single-page app (no server rendering): the build is static files, with index.html as the fallback for every
 * route, so the Go server (pallino-cloud) can embed it with //go:embed and serve it next to /v1.
 *
 * CSP: what the plan asks (docs/WEB.md): only our own scripts, plus 'wasm-unsafe-eval' to compile SQLite's
 * WebAssembly. Styles need 'unsafe-inline' (CodeMirror and Svelte set style attributes); images may come from the
 * web (bookmark previews). In production the Go server sends the same policy as a header.
 */
/** @type {import('@sveltejs/kit').Config} */
const config = {
	preprocess: vitePreprocess(),
	kit: {
		adapter: adapter({ fallback: 'index.html', precompress: false, strict: true }),
		serviceWorker: { register: false },
		csp: {
			mode: 'hash',
			directives: {
				'default-src': ['self'],
				'script-src': ['self', 'wasm-unsafe-eval'],
				'worker-src': ['self'],
				'style-src': ['self', 'unsafe-inline'],
				'img-src': ['self', 'data:', 'blob:', 'https:'],
				'font-src': ['self'],
				'connect-src': ['self'],
				'manifest-src': ['self'],
				'object-src': ['none'],
				'base-uri': ['self'],
				'form-action': ['self']
			}
		}
	}
};

export default config;
