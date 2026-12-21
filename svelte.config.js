import adapter from '@sveltejs/adapter-static';
import { vitePreprocess } from '@sveltejs/vite-plugin-svelte';

/**
 * A single-page app (no server rendering): the build is static files, with index.html as the fallback for every
 * route, so the Go server (pallino-cloud) can embed it with //go:embed and serve it next to /v1.
 *
 * CSP: what the plan asks (docs/WEB.md): only our own scripts, plus 'wasm-unsafe-eval' to compile SQLite's
 * WebAssembly. Styles need 'unsafe-inline' (CodeMirror and Svelte set style attributes); images may come from the
 * web (a picture linked in a note). In production the Go server sends the same policy as a header. The hash is Mermaid's, which
 * draws the notes' diagrams in a frame that inherits this policy (src/lib/ui/notes/diagrams.ts).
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
				'script-src': ['self', 'wasm-unsafe-eval', 'sha256-WB7X10vZBI0OOpE2OSfXLvIpQtdyJUayf3zCnjU5Drg='],
				'worker-src': ['self'],
				'style-src': ['self', 'unsafe-inline'],
				'img-src': ['self', 'data:', 'blob:', 'https:'],
				'font-src': ['self'],
				'connect-src': ['self', 'https://generativelanguage.googleapis.com', 'https://api.mistral.ai'],
				'manifest-src': ['self'],
				'object-src': ['none'],
				'base-uri': ['self'],
				'form-action': ['self']
			}
		}
	}
};

export default config;
